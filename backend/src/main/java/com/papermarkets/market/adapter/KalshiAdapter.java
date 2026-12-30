package com.papermarkets.market.adapter;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.papermarkets.market.Category;
import com.papermarkets.market.HistoryRange;
import com.papermarkets.market.MarketRef;
import com.papermarkets.market.MarketSnapshot;
import com.papermarkets.market.MarketSource;
import com.papermarkets.market.MarketStatus;
import com.papermarkets.market.OrderBook;
import com.papermarkets.market.OrderBook.Level;
import com.papermarkets.market.PricePoint;
import com.papermarkets.market.Sport;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Reads Kalshi's public trade API. No key is needed for market data. */
@Component
@Profile("!test")
public class KalshiAdapter implements MarketDataProvider {

  private static final Logger log = LoggerFactory.getLogger(KalshiAdapter.class);
  private static final Pattern TARGET_ID =
      Pattern.compile("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");
  private static final int EVENT_PAGE = 200;
  private static final int BATCH = 100;
  private static final int MAX_CHART_POINTS = 300;
  private static final Duration SPORTS_GAP = Duration.ofMinutes(30);

  private final ResilientHttp http;
  private final ProviderProperties.Kalshi config;
  private final Clock clock;

  /** Only a series names its sport. The list is long and hardly changes, so it is read rarely. */
  private final Map<String, Sport> sportBySeries = new ConcurrentHashMap<>();

  private final Lookup<String> logos = new Lookup<>(BATCH, this::readLogos);
  private volatile Instant sportsReadAt = Instant.MIN;
  private final SweepPositions positions;

  public KalshiAdapter(
      RestClient.Builder builder,
      ProviderProperties config,
      SweepPositions positions,
      Clock clock) {
    this.positions = positions;
    this.http = new ResilientHttp(source(), config.kalshi().url(), builder.clone(), config);
    this.config = config.kalshi();
    this.clock = clock;
  }

  @Override
  public MarketSource source() {
    return MarketSource.KALSHI;
  }

  /** Kalshi cannot sort by volume, so each run continues where the last one stopped. */
  @Override
  public synchronized void discoverMarkets(Consumer<List<MarketSnapshot>> pages) {
    String cursor = positions.load(source());
    for (int page = 0; page < config.discoverPages(); page++) {
      EventPage result;
      try {
        result = eventPage(cursor);
      } catch (ProviderUnavailableException e) {
        if (!ResilientHttp.isTransient(e.getCause())) {
          positions.save(source(), ""); // Too old to continue from. A busy exchange keeps it.
        }
        throw e;
      }
      logos.learn(
          result.events().stream().flatMap(this::busy).flatMap(m -> m.targets().stream()).toList());
      pages.accept(result.events().stream().flatMap(this::busyMarkets).toList());
      cursor = Objects.requireNonNullElse(result.cursor(), "");
      positions.save(source(), cursor);
      if (cursor.isEmpty()) {
        break; // Reached the end. The next run starts over.
      }
    }
  }

  private EventPage eventPage(String cursor) {
    return paced(client ->
        client
            .get()
            .uri(
                "/events?limit={limit}&status=open&with_nested_markets=true&cursor={cursor}",
                EVENT_PAGE,
                cursor)
            .retrieve()
            .body(EventPage.class));
  }

  private Stream<MarketSnapshot> busyMarkets(Event event) {
    return busy(event).map(m -> toSnapshot(m, event)).filter(Objects::nonNull);
  }

  private Stream<KalshiMarket> busy(Event event) {
    return Objects.requireNonNullElse(event.markets(), List.<KalshiMarket>of()).stream()
        .filter(
            m -> m.volume24h() != null && m.volume24h().compareTo(config.minDailyVolume()) >= 0);
  }

  @Override
  public List<MarketSnapshot> fetchMarkets(Collection<String> externalIds) {
    List<MarketSnapshot> found = new ArrayList<>();
    for (List<String> tickers : Batches.of(externalIds, BATCH)) {
      MarketPage result =
          paced(client ->
              client
                  .get()
                  .uri("/markets?limit={limit}&tickers={tickers}", BATCH, String.join(",", tickers))
                  .retrieve()
                  .body(MarketPage.class));
      result.markets().stream()
          .map(m -> toSnapshot(m, null))
          .filter(Objects::nonNull)
          .forEach(found::add);
    }
    return found;
  }

  @Override
  public Map<String, OrderBook> fetchOrderBooks(Collection<MarketRef> markets) {
    Map<String, OrderBook> books = new HashMap<>();
    List<String> tickers = markets.stream().map(MarketRef::externalId).distinct().toList();
    for (List<String> batch : Batches.of(tickers, BATCH)) {
      BookPage result =
          http.call(client ->
              client
                  .get()
                  .uri(uri ->
                      uri.path("/markets/orderbooks")
                          .queryParam("tickers", batch.toArray())
                          .build())
                  .retrieve()
                  .body(BookPage.class));
      Instant now = clock.instant();
      for (TickerBook book : result.orderbooks()) {
        // Kalshi lists bids only. A No bid at p is a Yes ask at 1 - p.
        List<Level> yesBids = levels(book.book().yes());
        List<Level> yesAsks = levels(book.book().no()).stream().map(Level::mirrored).toList();
        books.put(book.ticker(), OrderBook.of(yesBids, yesAsks, now));
      }
    }
    return books;
  }

  @Override
  public List<PricePoint> fetchHistory(MarketRef market, HistoryRange range, Instant openedAt) {
    if (market.seriesTicker() == null) {
      return List.of();
    }
    int minutes =
        switch (range) {
          case DAY -> 1;
          case WEEK, MONTH -> 60;
          case ALL -> 1440;
        };
    Instant end = clock.instant();
    Instant start = end.minus(range.length());
    if (openedAt != null && openedAt.isAfter(start)) {
      start = openedAt.minus(Duration.ofMinutes(minutes));
    }
    long from = start.getEpochSecond();
    CandlePage result =
        http.call(client ->
            client
                .get()
                .uri(
                    "/series/{series}/markets/{ticker}/candlesticks?start_ts={from}&end_ts={to}&period_interval={minutes}",
                    market.seriesTicker(),
                    market.externalId(),
                    from,
                    end.getEpochSecond(),
                    minutes)
                .retrieve()
                .body(CandlePage.class));
    List<PricePoint> points =
        result.candlesticks().stream()
            .filter(c -> c.closingPrice() != null)
            .map(c -> new PricePoint(Instant.ofEpochSecond(c.end()), c.closingPrice()))
            .toList();
    return thin(points);
  }

  /** Keeps the chart payload small, always including the newest point. */
  private static List<PricePoint> thin(List<PricePoint> points) {
    if (points.size() <= MAX_CHART_POINTS) {
      return points;
    }
    int step = Math.ceilDiv(points.size(), MAX_CHART_POINTS);
    List<PricePoint> kept = new ArrayList<>();
    for (int i = points.size() - 1; i >= 0; i -= step) {
      kept.addFirst(points.get(i));
    }
    return kept;
  }

  /** Public requests share a small budget, so background calls leave a gap between each other. */
  private <T> T paced(Function<RestClient, T> request) {
    try {
      Thread.sleep(config.requestGap());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new ProviderUnavailableException(source(), e);
    }
    return http.call(request);
  }

  /** Null when it is unknown for now. A missing sport must never stop the sync. */
  private Sport sportOf(Event event) {
    if (event == null || Category.fromKalshi(event.category()) != Category.SPORTS) {
      return null;
    }
    Instant now = clock.instant();
    if (!sportBySeries.containsKey(event.seriesTicker())
        && sportsReadAt.isBefore(now.minus(SPORTS_GAP))) {
      sportsReadAt = now;
      readSports();
    }
    return sportBySeries.get(event.seriesTicker());
  }

  private void readSports() {
    try {
      SeriesPage result =
          paced(client ->
              client.get().uri("/series?category=Sports").retrieve().body(SeriesPage.class));
      for (Series series : result.series()) {
        sportBySeries.put(
            series.ticker(), Sport.fromTags(Objects.requireNonNullElse(series.tags(), List.of())));
      }
    } catch (ProviderUnavailableException e) {
      log.warn("The sports of Kalshi's series are not available right now");
    }
  }

  /** The pictures of teams and players, by the id that markets refer to. */
  private Map<String, String> readLogos(List<String> ids) {
    TargetPage result =
        paced(client ->
            client
                .get()
                .uri(uri ->
                    uri.path("/structured_targets")
                        .queryParam("page_size", BATCH)
                        .queryParam("ids", ids.toArray())
                        .build())
                .retrieve()
                .body(TargetPage.class));
    Map<String, String> found = new HashMap<>();
    for (Target target : Objects.requireNonNullElse(result.targets(), List.<Target>of())) {
      if (target.details() != null && target.details().imageUrl() != null) {
        found.put(target.id(), target.details().imageUrl());
      }
    }
    return found;
  }

  /** Returns null for anything that is not a plain 1-credit binary market. */
  private MarketSnapshot toSnapshot(KalshiMarket m, Event event) {
    boolean plain =
        "binary".equals(m.marketType())
            && (m.notional() == null || m.notional().compareTo(BigDecimal.ONE) == 0);
    if (!plain || m.title() == null) {
      return null;
    }
    BigDecimal payout = payout(m);
    // One team or player, or both teams when the market is about the whole game.
    List<String> pictures = m.targets().stream().flatMap(id -> logos.get(id).stream()).toList();
    String yes = Objects.requireNonNullElse(m.yesSubTitle(), "");
    String title = yes.isBlank() || m.title().contains(yes) ? m.title() : m.title() + ": " + yes;
    return new MarketSnapshot(
        source(),
        m.ticker(),
        event == null ? null : event.title(),
        title,
        m.rules(),
        event == null ? null : Category.fromKalshi(event.category()),
        sportOf(event),
        "Yes",
        "No",
        null,
        pictures.isEmpty() ? null : pictures.getFirst(),
        pictures.size() < 2 ? null : pictures.get(1),
        event == null ? null : "https://kalshi.com/markets/" + event.seriesTicker().toLowerCase(),
        null,
        event == null ? null : event.seriesTicker(),
        status(m, payout),
        inRange(m.yesBid()),
        inRange(m.yesAsk()),
        inRange(m.lastPrice()),
        m.volume24h(),
        m.volume(),
        m.openTime(),
        m.closeTime(),
        payout,
        payout == null ? null : Objects.requireNonNullElse(m.settledAt(), clock.instant()));
  }

  private static MarketStatus status(KalshiMarket m, BigDecimal payout) {
    if (payout != null) {
      return MarketStatus.RESOLVED;
    }
    return switch (Objects.requireNonNullElse(m.status(), "")) {
      case "active" -> MarketStatus.OPEN;
      case "initialized", "inactive" -> MarketStatus.PAUSED;
      default -> MarketStatus.CLOSED;
    };
  }

  /** Only "finalized" is terminal. A determined result can still be disputed and amended. */
  private static BigDecimal payout(KalshiMarket m) {
    if (!"finalized".equals(m.status())) {
      return null;
    }
    BigDecimal value = inRange(m.settlementValue());
    if (value == null) {
      value =
          switch (Objects.requireNonNullElse(m.result(), "")) {
            case "yes" -> BigDecimal.ONE;
            case "no" -> BigDecimal.ZERO;
            default -> null;
          };
    }
    if (value == null) {
      log.warn("Kalshi market {} is finalized without a usable result", m.ticker());
    }
    return value;
  }

  private static BigDecimal inRange(BigDecimal price) {
    return price == null || price.signum() < 0 || price.compareTo(BigDecimal.ONE) > 0
        ? null
        : price;
  }

  private static List<Level> levels(List<List<BigDecimal>> pairs) {
    return pairs == null
        ? List.of()
        : pairs.stream().map(p -> new Level(p.get(0), p.get(1))).toList();
  }

  record EventPage(List<Event> events, String cursor) {}

  record Event(
      String title,
      String category,
      @JsonProperty("series_ticker") String seriesTicker,
      List<KalshiMarket> markets) {}

  record SeriesPage(List<Series> series) {}

  record Series(String ticker, List<String> tags) {}

  record TargetPage(@JsonProperty("structured_targets") List<Target> targets) {}

  record Target(String id, TargetDetails details) {}

  record TargetDetails(@JsonProperty("image_url") String imageUrl) {}

  record MarketPage(List<KalshiMarket> markets) {}

  record KalshiMarket(
      String ticker,
      String title,
      String status,
      String result,
      @JsonProperty("market_type") String marketType,
      @JsonProperty("yes_sub_title") String yesSubTitle,
      @JsonProperty("rules_primary") String rules,
      @JsonProperty("notional_value_dollars") BigDecimal notional,
      @JsonProperty("yes_bid_dollars") BigDecimal yesBid,
      @JsonProperty("yes_ask_dollars") BigDecimal yesAsk,
      @JsonProperty("last_price_dollars") BigDecimal lastPrice,
      @JsonProperty("volume_24h_fp") BigDecimal volume24h,
      @JsonProperty("volume_fp") BigDecimal volume,
      @JsonProperty("open_time") Instant openTime,
      @JsonProperty("close_time") Instant closeTime,
      @JsonProperty("settlement_value_dollars") BigDecimal settlementValue,
      @JsonProperty("settlement_ts") Instant settledAt,
      @JsonProperty("custom_strike") Map<String, Object> strike) {

    /** The ids of the teams or players that the market names, the away team first. */
    List<String> targets() {
      return strike == null
          ? List.of()
          : strike.entrySet().stream()
              .filter(e -> e.getValue() instanceof String id && TARGET_ID.matcher(id).matches())
              .sorted(Map.Entry.comparingByKey())
              .map(e -> (String) e.getValue())
              .toList();
    }
  }

  record BookPage(List<TickerBook> orderbooks) {}

  record TickerBook(String ticker, @JsonProperty("orderbook_fp") Book book) {}

  record Book(
      @JsonProperty("yes_dollars") List<List<BigDecimal>> yes,
      @JsonProperty("no_dollars") List<List<BigDecimal>> no) {}

  record CandlePage(List<Candle> candlesticks) {}

  record Candle(
      @JsonProperty("end_period_ts") long end,
      CandlePrice price,
      @JsonProperty("yes_bid") CandlePrice bid,
      @JsonProperty("yes_ask") CandlePrice ask) {

    /** The last trade in the period, or the middle of the quote when nothing traded. */
    BigDecimal closingPrice() {
      if (price != null && price.close() != null) {
        return price.close();
      }
      if (bid == null || ask == null || bid.close() == null || ask.close() == null) {
        return price == null ? null : price.previous();
      }
      return bid.close().add(ask.close()).divide(BigDecimal.TWO);
    }
  }

  record CandlePrice(
      @JsonProperty("close_dollars") BigDecimal close,
      @JsonProperty("previous_dollars") BigDecimal previous) {}
}
