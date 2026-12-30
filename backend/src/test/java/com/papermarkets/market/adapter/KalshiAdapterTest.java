package com.papermarkets.market.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.papermarkets.market.Category;
import com.papermarkets.market.HistoryRange;
import com.papermarkets.market.MarketRef;
import com.papermarkets.market.MarketSnapshot;
import com.papermarkets.market.MarketSource;
import com.papermarkets.market.MarketStatus;
import com.papermarkets.market.OrderBook;
import com.papermarkets.market.Sport;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.web.client.RestClient;

/** Payloads are trimmed copies of real responses from December 2026. */
class KalshiAdapterTest {

  private StubServer server;
  private KalshiAdapter adapter;
  private String saved = "";
  private final SweepPositions positions =
      new SweepPositions() {
        @Override
        public String load(MarketSource source) {
          return saved;
        }

        @Override
        public void save(MarketSource source, String cursor) {
          saved = cursor;
        }
      };

  @BeforeEach
  void start() throws IOException {
    server = new StubServer();
    adapter =
        new KalshiAdapter(RestClient.builder(), server.properties(), positions, Clock.systemUTC());
  }

  @AfterEach
  void stop() {
    server.close();
  }

  private List<MarketSnapshot> discover() {
    List<MarketSnapshot> found = new ArrayList<>();
    adapter.discoverMarkets(found::addAll);
    return found;
  }

  private static String market(String ticker, String volume, String status, String extra) {
    return """
    {"ticker":"%s","title":"Who will win?","yes_sub_title":"Alice","market_type":"binary",
     "notional_value_dollars":"1.0000","status":"%s","yes_bid_dollars":"0.4000",
     "yes_ask_dollars":"0.4200","last_price_dollars":"0.4100","volume_24h_fp":"%s",
     "volume_fp":"900.50","close_time":"2027-01-01T04:59:00Z"%s}\
    """
        .formatted(ticker, status, volume, extra);
  }

  private static String events(String cursor, String... markets) {
    return """
    {"cursor":"%s","events":[{"title":"The race","category":"Elections",
     "series_ticker":"KXRACE","markets":[%s]}]}\
    """
        .formatted(cursor, String.join(",", markets));
  }

  @Test
  void keepsBusyMarketsAndContinuesTheSweepNextTime() {
    server
        .reply(
            200, events("page2", market("A", "500", "active", ""), market("B", "3", "active", "")))
        .reply(200, events("page3", market("C", "100", "active", "")))
        .reply(200, events("", market("D", "100", "active", "")));
    List<MarketSnapshot> first = discover();
    assertThat(first).extracting(MarketSnapshot::externalId).containsExactly("A", "C");
    assertThat(first.getFirst().title()).isEqualTo("Who will win?: Alice");
    assertThat(first.getFirst().category()).isEqualTo(Category.POLITICS);
    assertThat(first.getFirst().seriesTicker()).isEqualTo("KXRACE");

    assertThat(discover()).extracting(MarketSnapshot::externalId).containsExactly("D");
    assertThat(server.requests.get(2)).contains("cursor=page3");
  }

  @Test
  void keepsWhatItReadWhenALaterPageFails() {
    server.reply(200, events("page2", market("A", "500", "active", ""))).reply(503, "{}");
    List<MarketSnapshot> found = new ArrayList<>();
    assertThatThrownBy(() -> adapter.discoverMarkets(found::addAll))
        .isInstanceOf(ProviderUnavailableException.class);
    assertThat(found).hasSize(1);
    assertThat(saved).isEqualTo("page2");
  }

  @Test
  void keepsItsPlaceWhenKalshiIsBusy() {
    saved = "page7";
    server.reply(429, "{}");
    assertThatThrownBy(this::discover).isInstanceOf(ProviderUnavailableException.class);
    assertThat(saved).isEqualTo("page7");
  }

  @Test
  void startsOverWhenTheSavedPositionNoLongerWorks() {
    saved = "expired";
    server.reply(400, "{}");
    assertThatThrownBy(this::discover).isInstanceOf(ProviderUnavailableException.class);
    assertThat(saved).isEmpty();
  }

  @Test
  void asksForTheSportOfASeriesOnce() {
    String game = events("", market("A", "500", "active", ""), market("B", "500", "active", ""));
    game = game.replace("Elections", "Sports");
    server
        .reply(200, game)
        .reply(200, "{\"series\":[{\"ticker\":\"KXRACE\",\"tags\":[\"Basketball\"]}]}")
        .reply(200, game);
    assertThat(discover())
        .extracting(MarketSnapshot::sport)
        .containsExactly(Sport.BASKETBALL, Sport.BASKETBALL);
    assertThat(discover()).hasSize(2);
    assertThat(server.requests).hasSize(3);
  }

  @Test
  void findsTheLogosOfTeamsOnceAndLivesWithoutThem() {
    String away = "d3c8c2ac-c4a0-4d67-8b16-53cb91118dfc";
    String home = "65569528-1888-40aa-9d62-2b0e8142a9b4";
    String page =
        events(
            "",
            market(
                "A",
                "500",
                "active",
                ",\"custom_strike\":{\"basketball_team\":\"%s\"}".formatted(home)),
            market(
                "B",
                "500",
                "active",
                ",\"custom_strike\":{\"home_team_id\":\"%s\",\"away_team_id\":\"%s\"}"
                    .formatted(home, away)),
            market("C", "500", "active", ",\"custom_strike\":{\"Word\":\"Tariff\"}"));
    server
        .reply(200, page)
        .reply(400, "{}")
        .reply(200, page)
        .reply(
            200,
            """
            {"structured_targets":[
              {"id":"%s","type":"basketball_team","details":{"image_url":"https://k/det.webp"}},
              {"id":"%s","type":"basketball_team","details":{"image_url":"https://k/nop.webp"}}]}\
            """
                .formatted(home, away))
        .reply(200, page);
    assertThat(discover()).hasSize(3).allMatch(m -> m.logoUrl() == null);

    List<MarketSnapshot> found = discover();
    assertThat(found)
        .extracting(MarketSnapshot::logoUrl)
        .containsExactly("https://k/det.webp", "https://k/nop.webp", null);
    assertThat(found)
        .extracting(MarketSnapshot::otherLogoUrl)
        .containsExactly(null, "https://k/det.webp", null);
    int requests = server.requests.size();
    assertThat(discover().getFirst().logoUrl()).isEqualTo("https://k/det.webp");
    assertThat(server.requests).hasSize(requests + 1);
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      textBlock =
          """
          finalized  | "result":"yes","settlement_value_dollars":"1.0000"    | RESOLVED | 1
          finalized  | "result":"no","settlement_value_dollars":"0.0000"     | RESOLVED | 0
          finalized  | "result":"scalar","settlement_value_dollars":"0.3700" | RESOLVED | 0.37
          finalized  | "result":"no"                                         | RESOLVED | 0
          finalized  | "result":""                                           | CLOSED   |
          # the result is known here, but it can still be disputed
          determined | "result":"yes","settlement_value_dollars":"1.0000"    | CLOSED   |
          disputed   | "result":"yes"                                        | CLOSED   |
          inactive   | "result":""                                           | PAUSED   |
          """)
  void paysOutOnlyFinalResults(String raw, String extra, MarketStatus status, String payout) {
    server.reply(200, "{\"markets\":[" + market("A", "1", raw, "," + extra) + "]}");
    MarketSnapshot m = adapter.fetchMarkets(List.of("A")).getFirst();
    assertThat(m.status()).isEqualTo(status);
    if (payout == null) {
      assertThat(m.yesPayout()).isNull();
    } else {
      assertThat(m.yesPayout()).isEqualByComparingTo(payout);
    }
  }

  @Test
  void turnsNoBidsIntoYesAsks() {
    server.reply(
        200,
        """
        {"orderbooks":[{"ticker":"A","orderbook_fp":{
          "yes_dollars":[["0.0100","200.00"],["0.4200","13.00"]],
          "no_dollars":[["-0.0100","9.00"],["0.0000","9.00"],["0.4500","20.00"],["0.5600","17.00"]]}}]}\
        """);
    OrderBook book = adapter.fetchOrderBooks(List.of(new MarketRef("A", null, "S"))).get("A");
    assertThat(book.bestBid().orElseThrow().price()).isEqualByComparingTo("0.42");
    assertThat(book.bestAsk().orElseThrow().price()).isEqualByComparingTo("0.44");
    assertThat(book.bestAsk().orElseThrow().size()).isEqualByComparingTo("17");
    assertThat(book.asks()).hasSize(2);
  }

  @Test
  void usesTheMiddleOfTheQuoteWhenNothingTraded() {
    server.reply(
        200,
        """
        {"candlesticks":[
          {"end_period_ts":1797969600,"price":{"close_dollars":"0.3000"}},
          {"end_period_ts":1797980400,"price":{"previous_dollars":"0.1200"},
           "yes_ask":{"close_dollars":"0.1200"},"yes_bid":{"close_dollars":"0.1000"}}]}\
        """);
    var points =
        adapter.fetchHistory(new MarketRef("A", null, "S"), HistoryRange.WEEK, Instant.EPOCH);
    assertThat(points.get(0).price()).isEqualByComparingTo("0.30");
    assertThat(points.get(1).price()).isEqualByComparingTo("0.11");
  }
}
