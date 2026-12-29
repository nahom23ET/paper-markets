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
import java.util.function.Function;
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
  private static final int EVENT_PAGE = 200;
  private static final int BATCH = 100;
  private static final int MAX_CHART_POINTS = 300;

  private final ResilientHttp http;
  private final ProviderProperties.Kalshi config;
  private final Clock clock;

  /**
   * Where the next discovery run continues. Kalshi cannot sort by volume, so runs sweep the list.
   */
  private String sweepCursor = "";

  public KalshiAdapter(RestClient.Builder builder, ProviderProperties config, Clock clock) {
    this.http = new ResilientHttp(source(), config.kalshi().url(), builder.clone(), config);
    this.config = config.kalshi();
    this.clock = clock;
  }

  @Override
  public MarketSource source() {
    return MarketSource.KALSHI;
  }

  @Override
  public synchronized List<MarketSnapshot> discoverMarkets() {
    List<MarketSnapshot> found = new ArrayList<>();
    for (int page = 0; page < config.discoverPages(); page++) {
      String cursor = sweepCursor;
      EventPage result =
          paced(client ->
              client
                  .get()
                  .uri(
                      "/events?limit={limit}&status=open&with_nested_markets=true&cursor={cursor}",
                      EVENT_PAGE,
                      cursor)
                  .retrieve()
                  .body(EventPage.class));
      for (Event event : result.events()) {
        for (KalshiMarket market :
            Objects.requireNonNullElse(event.markets(), List.<KalshiMarket>of())) {
          if (market.volume24h() != null
              && market.volume24h().compareTo(config.minDailyVolume()) >= 0) {
            MarketSnapshot snapshot = toSnapshot(market, event);
            if (snapshot != null) {
              found.add(snapshot);
            }
          }
        }
      }
      sweepCursor = Objects.requireNonNullElse(result.cursor(), "");
      if (sweepCursor.isEmpty()) {
        break; // Reached the end. The next run starts over.
      }
    }
    return found;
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

  /** Returns null for anything that is not a plain 1-credit binary market. */
  private MarketSnapshot toSnapshot(KalshiMarket m, Event event) {
    boolean plain =
        "binary".equals(m.marketType())
            && (m.notional() == null || m.notional().compareTo(BigDecimal.ONE) == 0);
    if (!plain || m.title() == null) {
      return null;
    }
    BigDecimal payout = payout(m);
    String yes = Objects.requireNonNullElse(m.yesSubTitle(), "");
    String title = yes.isBlank() || m.title().contains(yes) ? m.title() : m.title() + ": " + yes;
    return new MarketSnapshot(
        source(),
        m.ticker(),
        event == null ? null : event.title(),
        title,
        m.rules(),
        event == null ? null : Category.fromKalshi(event.category()),
        "Yes",
        "No",
        null,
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
      @JsonProperty("settlement_ts") Instant settledAt) {}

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
