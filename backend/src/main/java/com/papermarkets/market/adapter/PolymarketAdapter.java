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
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Reads Polymarket's public Gamma (markets), CLOB (order books) and Data (price history) APIs. */
@Component
@Profile("!test")
public class PolymarketAdapter implements MarketDataProvider {

  private static final Logger log = LoggerFactory.getLogger(PolymarketAdapter.class);
  private static final int PAGE = 100;
  private static final int GAME_BATCH = 50;
  private static final int MAX_HISTORY_PAGES = 5;
  private static final DateTimeFormatter SQL_TIME =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss[.SSSSSS][.SSSSS][.SSSS][.SSS][.SS][.S]X");

  private final ResilientHttp gamma;
  private final ResilientHttp clob;
  private final ResilientHttp data;
  private final int discoverPages;
  private final JsonMapper json;
  private final Clock clock;
  private final Lookup<List<Team>> teams = new Lookup<>(GAME_BATCH, this::readTeams);

  public PolymarketAdapter(
      RestClient.Builder builder, ProviderProperties config, JsonMapper json, Clock clock) {
    this.gamma =
        new ResilientHttp(source(), config.polymarket().gammaUrl(), builder.clone(), config);
    this.clob = new ResilientHttp(source(), config.polymarket().clobUrl(), builder.clone(), config);
    this.data = new ResilientHttp(source(), config.polymarket().dataUrl(), builder.clone(), config);
    this.discoverPages = config.polymarket().discoverPages();
    this.json = json;
    this.clock = clock;
  }

  @Override
  public MarketSource source() {
    return MarketSource.POLYMARKET;
  }

  @Override
  public void discoverMarkets(Consumer<List<MarketSnapshot>> pages) {
    String cursor = null;
    for (int page = 0; page < discoverPages; page++) {
      String after = cursor;
      GammaPage result =
          gamma.call(http ->
              http.get()
                  .uri(uri -> {
                    uri.path("/markets/keyset")
                        .queryParam("limit", PAGE)
                        .queryParam("closed", false)
                        .queryParam("order", "volume24hr")
                        .queryParam("ascending", false)
                        .queryParam("include_tag", true);
                    if (after != null) {
                      uri.queryParam("after_cursor", "{cursor}");
                      return uri.build(after);
                    }
                    return uri.build();
                  })
                  .retrieve()
                  .body(GammaPage.class));
      teams.learn(
          result.markets().stream()
              .map(PolymarketAdapter::event)
              .filter(e -> e != null && e.gameId() != null)
              .map(GammaEvent::id)
              .toList());
      pages.accept(convert(result));
      cursor = result.nextCursor();
      if (cursor == null || cursor.isBlank()) {
        break;
      }
    }
  }

  @Override
  public List<MarketSnapshot> fetchMarkets(Collection<String> externalIds) {
    List<MarketSnapshot> found = new ArrayList<>();
    for (List<String> ids : Batches.of(externalIds, PAGE)) {
      // The listing hides closed markets unless it is asked for them, so ask both ways.
      for (boolean closed : new boolean[] {false, true}) {
        GammaPage result =
            gamma.call(http ->
                http.get()
                    .uri(uri ->
                        uri.path("/markets/keyset")
                            .queryParam("limit", PAGE)
                            .queryParam("closed", closed)
                            .queryParam("include_tag", true)
                            .queryParam("id", ids.toArray())
                            .build())
                    .retrieve()
                    .body(GammaPage.class));
        found.addAll(convert(result));
      }
    }
    return found;
  }

  @Override
  public List<MarketSnapshot> fetchFinished(Instant since) {
    GammaPage result =
        gamma.call(http ->
            http.get()
                .uri(uri ->
                    uri.path("/markets/keyset")
                        .queryParam("limit", PAGE)
                        .queryParam("closed", true)
                        .queryParam("order", "volumeNum")
                        .queryParam("ascending", false)
                        .queryParam("include_tag", true)
                        .queryParam("end_date_min", since)
                        .queryParam("end_date_max", clock.instant())
                        .build())
                .retrieve()
                .body(GammaPage.class));
    // The planned end can be long after the result, so the real one is checked here.
    return convert(result).stream()
        .filter(m -> m.resolvedAt() != null && m.resolvedAt().isAfter(since))
        .toList();
  }

  @Override
  public Map<String, OrderBook> fetchOrderBooks(Collection<MarketRef> markets) {
    Map<String, String> idByToken =
        markets.stream()
            .filter(m -> m.yesToken() != null)
            .collect(Collectors.toMap(MarketRef::yesToken, MarketRef::externalId, (a, b) -> a));
    Map<String, OrderBook> books = new HashMap<>();
    for (List<String> tokens : Batches.of(idByToken.keySet(), PAGE)) {
      List<Map<String, String>> body = tokens.stream().map(t -> Map.of("token_id", t)).toList();
      ClobBook[] result =
          clob.call(http ->
              http.post()
                  .uri("/books")
                  .contentType(MediaType.APPLICATION_JSON)
                  .body(body)
                  .retrieve()
                  .body(ClobBook[].class));
      Instant now = clock.instant();
      for (ClobBook book : result) {
        books.put(
            idByToken.get(book.assetId()),
            OrderBook.of(levels(book.bids()), levels(book.asks()), now));
      }
    }
    return books;
  }

  @Override
  public List<PricePoint> fetchHistory(MarketRef market, HistoryRange range, Instant openedAt) {
    String interval =
        switch (range) {
          case DAY -> "1d";
          case WEEK -> "1w";
          case MONTH -> "1m";
          case ALL -> "max";
        };
    int bucket =
        switch (range) {
          case DAY -> 300;
          case WEEK -> 1800;
          case MONTH -> 10_800;
          case ALL -> 43_200;
        };
    List<PricePoint> points = new ArrayList<>();
    String cursor = null;
    for (int page = 0; page < MAX_HISTORY_PAGES; page++) {
      String after = cursor;
      History result =
          data.call(http ->
              http.get()
                  .uri(uri -> {
                    uri.path("/v2/prices-history")
                        .queryParam("token_id", market.yesToken())
                        .queryParam("interval", interval)
                        .queryParam("bucket_seconds", bucket);
                    if (after != null) {
                      uri.queryParam("cursor", "{cursor}");
                      return uri.build(after);
                    }
                    return uri.build();
                  })
                  .retrieve()
                  .body(History.class));
      if (result.data() != null) {
        result.data().stream()
            .filter(p -> p.price() != null)
            .forEach(
                p -> points.add(new PricePoint(Instant.ofEpochSecond(p.timestamp()), p.price())));
      }
      cursor = result.pagination() == null ? null : result.pagination().nextCursor();
      if (cursor == null) {
        break;
      }
    }
    return points;
  }

  /** The market list leaves the teams out, so the games are asked for them. */
  private Map<String, List<Team>> readTeams(List<String> eventIds) {
    GammaEvent[] result =
        gamma.call(http ->
            http.get()
                .uri(uri ->
                    uri.path("/events")
                        .queryParam("limit", GAME_BATCH)
                        .queryParam("include_markets", false)
                        .queryParam("id", eventIds.toArray())
                        .build())
                .retrieve()
                .body(GammaEvent[].class));
    Map<String, List<Team>> found = new HashMap<>();
    for (GammaEvent event : result) {
      if (event.teams() != null && event.teams().size() == 2) {
        found.put(event.id(), event.teams());
      }
    }
    return found;
  }

  /** The Yes team first, only the team a question names, or both for a whole game. */
  private List<String> logos(GammaMarket m, List<String> outcomes, GammaEvent event) {
    List<Team> both =
        event == null || event.id() == null ? List.of() : teams.get(event.id()).orElse(List.of());
    if (both.stream().anyMatch(t -> t.name() == null || t.logo() == null)) {
      return List.of();
    }
    List<Team> named = both.stream().filter(t -> m.question().contains(t.name())).toList();
    boolean teamsAreOutcomes = both.stream().anyMatch(t -> outcomes.contains(t.name()));
    List<Team> shown = named.size() == 1 && !teamsAreOutcomes ? named : both;
    return shown.stream()
        .sorted(Comparator.comparing(t -> !outcomes.getFirst().equals(t.name())))
        .map(Team::logo)
        .toList();
  }

  private static GammaEvent event(GammaMarket m) {
    return m.events() == null || m.events().isEmpty() ? null : m.events().getFirst();
  }

  private List<MarketSnapshot> convert(GammaPage page) {
    return page.markets().stream().map(this::toSnapshot).filter(Objects::nonNull).toList();
  }

  /** Returns null for anything that is not a usable two-outcome market. */
  private MarketSnapshot toSnapshot(GammaMarket m) {
    try {
      List<String> outcomes = strings(m.outcomes());
      List<String> tokens = strings(m.clobTokenIds());
      if (outcomes.size() != 2 || tokens.size() != 2 || m.question() == null) {
        return null;
      }
      BigDecimal payout = payout(m);
      List<String> tags =
          m.tags() == null
              ? List.of()
              : m.tags().stream().map(Tag::slug).filter(Objects::nonNull).toList();
      Category category = tags.isEmpty() ? null : Category.fromPolymarketTags(tags);
      GammaEvent event = event(m);
      List<String> logos = logos(m, outcomes, event);
      return new MarketSnapshot(
          source(),
          m.id(),
          event == null ? null : event.title(),
          title(m.question(), event),
          m.description(),
          category,
          category == Category.SPORTS ? Sport.fromTags(tags) : null,
          outcomes.get(0),
          outcomes.get(1),
          m.image(),
          logos.isEmpty() ? null : logos.getFirst(),
          logos.size() < 2 ? null : logos.get(1),
          event == null ? null : "https://polymarket.com/event/" + event.slug(),
          tokens.getFirst(),
          null,
          status(m, payout),
          m.bestBid(),
          m.bestAsk(),
          m.lastTradePrice(),
          m.volume24hr(),
          m.volumeNum(),
          instant(m.startDate()),
          instant(m.endDate()),
          payout,
          payout == null
              ? null
              : Objects.requireNonNullElse(instant(m.closedTime()), clock.instant()));
    } catch (JacksonException e) {
      log.warn("Skipping Polymarket market {} with unreadable outcomes", m.id());
      return null;
    }
  }

  /** "O/U 49.5" means nothing without the game it belongs to. */
  private static String title(String question, GammaEvent event) {
    if (event == null || event.title() == null || question.contains("?")) {
      return question;
    }
    return question.contains(event.title()) ? question : event.title() + ": " + question;
  }

  private static MarketStatus status(GammaMarket m, BigDecimal payout) {
    if (payout != null) {
      return MarketStatus.RESOLVED;
    }
    if (Boolean.TRUE.equals(m.closed())) {
      return MarketStatus.CLOSED;
    }
    return Boolean.TRUE.equals(m.active()) && Boolean.TRUE.equals(m.acceptingOrders())
        ? MarketStatus.OPEN
        : MarketStatus.PAUSED;
  }

  /**
   * The final Yes payout, or null while the result can still change. A price of 1 is not enough:
   * the market must also be closed and marked resolved, since a proposed result can be disputed.
   */
  private BigDecimal payout(GammaMarket m) {
    boolean resolved =
        "resolved".equals(m.resolutionStatus()) || "resolved".equals(m.umaResolutionStatus());
    if (!resolved || !Boolean.TRUE.equals(m.closed()) || m.outcomePrices() == null) {
      return null;
    }
    List<String> prices = strings(m.outcomePrices());
    if (prices.size() != 2) {
      return null;
    }
    BigDecimal yes = new BigDecimal(prices.get(0));
    BigDecimal no = new BigDecimal(prices.get(1));
    boolean sane =
        yes.signum() >= 0 && no.signum() >= 0 && yes.add(no).compareTo(BigDecimal.ONE) == 0;
    if (!sane) {
      log.warn("Polymarket market {} is resolved with odd payouts {}", m.id(), prices);
      return null;
    }
    return yes;
  }

  /** Gamma encodes some lists as a string that contains JSON. */
  private List<String> strings(String encoded) {
    return encoded == null
        ? List.of()
        : json.readValue(encoded, new TypeReference<List<String>>() {});
  }

  private static Instant instant(String value) {
    if (value == null) {
      return null;
    }
    try {
      return value.contains("T")
          ? OffsetDateTime.parse(value).toInstant()
          : OffsetDateTime.parse(value, SQL_TIME).toInstant();
    } catch (DateTimeParseException e) {
      return null;
    }
  }

  private static List<Level> levels(List<ClobLevel> levels) {
    return levels == null
        ? List.of()
        : levels.stream().map(l -> new Level(l.price(), l.size())).toList();
  }

  record GammaPage(List<GammaMarket> markets, @JsonProperty("next_cursor") String nextCursor) {}

  record GammaMarket(
      String id,
      String question,
      String description,
      String image,
      String outcomes,
      String outcomePrices,
      String clobTokenIds,
      Boolean active,
      Boolean closed,
      Boolean acceptingOrders,
      String resolutionStatus,
      String umaResolutionStatus,
      BigDecimal bestBid,
      BigDecimal bestAsk,
      BigDecimal lastTradePrice,
      BigDecimal volume24hr,
      BigDecimal volumeNum,
      String startDate,
      String endDate,
      String closedTime,
      List<GammaEvent> events,
      List<Tag> tags) {}

  record GammaEvent(String id, String title, String slug, Long gameId, List<Team> teams) {}

  record Team(String name, String logo) {}

  record Tag(String slug) {}

  record ClobBook(
      @JsonProperty("asset_id") String assetId, List<ClobLevel> bids, List<ClobLevel> asks) {}

  record ClobLevel(BigDecimal price, BigDecimal size) {}

  record History(List<HistoryPoint> data, Pagination pagination) {}

  record HistoryPoint(long timestamp, BigDecimal price) {}

  record Pagination(@JsonProperty("next_cursor") String nextCursor) {}
}
