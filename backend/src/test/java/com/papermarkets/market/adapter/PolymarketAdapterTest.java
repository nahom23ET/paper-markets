package com.papermarkets.market.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import com.papermarkets.market.Category;
import com.papermarkets.market.HistoryRange;
import com.papermarkets.market.MarketRef;
import com.papermarkets.market.MarketSnapshot;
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
import tools.jackson.databind.json.JsonMapper;

/** Payloads are trimmed copies of real responses from December 2026. */
class PolymarketAdapterTest {

  private StubServer server;
  private PolymarketAdapter adapter;

  @BeforeEach
  void start() throws IOException {
    server = new StubServer();
    adapter =
        new PolymarketAdapter(
            RestClient.builder(), server.properties(), JsonMapper.shared(), Clock.systemUTC());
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

  private static String market(String extra) {
    return """
    {"markets":[{"id":"42","question":"O/U 49.5","outcomes":"[\\"Over\\", \\"Under\\"]",
     "clobTokenIds":"[\\"111\\", \\"222\\"]","active":true,"bestBid":0.52,"bestAsk":0.53,
     "lastTradePrice":0.525,"volume24hr":425886.123456,"endDate":"2026-12-29T22:30:00Z",
     "events":[{"title":"Oklahoma State vs. Clemson","slug":"okst-clem"}],
     "tags":[{"slug":"cfb"},{"slug":"sports"}],%s}]}\
    """
        .formatted(extra);
  }

  @Test
  void readsAnOpenMarket() {
    server.reply(200, market("\"closed\":false,\"acceptingOrders\":true"));
    MarketSnapshot m = discover().getFirst();
    assertThat(m.title()).isEqualTo("Oklahoma State vs. Clemson: O/U 49.5");
    assertThat(m.yesLabel()).isEqualTo("Over");
    assertThat(m.noLabel()).isEqualTo("Under");
    assertThat(m.yesToken()).isEqualTo("111");
    assertThat(m.category()).isEqualTo(Category.SPORTS);
    assertThat(m.sport()).isEqualTo(Sport.FOOTBALL);
    assertThat(m.status()).isEqualTo(MarketStatus.OPEN);
    assertThat(m.yesBid()).isEqualByComparingTo("0.52");
    assertThat(m.yesPayout()).isNull();
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      textBlock =
          """
          Suns vs. Hawks: O/U 220   | Over  | Under | hawks | suns
          Will Suns win on Dec 30?  | Yes   | No    | suns  |
          Suns vs. Hawks            | Suns  | Hawks | suns  | hawks
          Spread: Suns (-3.5)       | Suns  | Hawks | suns  | hawks
          """)
  void showsTheTeamsThatAMarketIsAbout(
      String question, String yes, String no, String logo, String other) {
    server
        .reply(
            200,
            """
            {"markets":[{"id":"42","question":"%s","outcomes":"[\\"%s\\", \\"%s\\"]",
             "clobTokenIds":"[\\"111\\", \\"222\\"]","active":true,
             "events":[{"id":"7","title":"Suns vs. Hawks","slug":"s","gameId":20024351}]}]}\
            """
                .formatted(question, yes, no))
        .reply(
            200,
            """
            [{"id":"7","title":"Suns vs. Hawks","teams":[
              {"name":"Hawks","logo":"hawks"},{"name":"Suns","logo":"suns"}]}]\
            """);
    MarketSnapshot m = discover().getFirst();
    assertThat(m.logoUrl()).isEqualTo(logo);
    assertThat(m.otherLogoUrl()).isEqualTo(other);
    assertThat(server.requests.get(1)).contains("id=7").contains("include_markets=false");
  }

  @Test
  void followsTheCursorUpToThePageLimit() {
    server.reply(
        200,
        market("\"closed\":false,\"acceptingOrders\":true")
            .replaceFirst("}]}$", "}],\"next_cursor\":\"abc=\"}"));
    assertThat(discover()).hasSize(2);
    assertThat(server.requests.get(1)).contains("after_cursor=abc=");
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      textBlock =
          """
          # resolved on the older and the newer protocol version, and a split result
          "umaResolutionStatus":"resolved" | 1   | 0   | RESOLVED | 1
          "resolutionStatus":"resolved"    | 0   | 1   | RESOLVED | 0
          "resolutionStatus":"resolved"    | 0.5 | 0.5 | RESOLVED | 0.5
          # a proposed result can still be disputed, whatever the price says
          "umaResolutionStatus":"proposed" | 1   | 0   | CLOSED   |
          # prices that do not add up are never paid out
          "resolutionStatus":"resolved"    | 1   | 1   | CLOSED   |
          """)
  void paysOutOnlyFinalResults(
      String flag, String yes, String no, MarketStatus status, String payout) {
    server.reply(
        200,
        market(
            "\"closed\":true,\"acceptingOrders\":false,%s,\"outcomePrices\":\"[\\\"%s\\\", \\\"%s\\\"]\""
                .formatted(flag, yes, no)));
    MarketSnapshot m = adapter.fetchMarkets(List.of("42")).getFirst();
    assertThat(m.status()).isEqualTo(status);
    if (payout == null) {
      assertThat(m.yesPayout()).isNull();
    } else {
      assertThat(m.yesPayout()).isEqualByComparingTo(payout);
      assertThat(m.resolvedAt()).isNotNull();
    }
  }

  @Test
  void skipsAMarketItCannotRead() {
    server.reply(
        200,
        "{\"markets\":[{\"id\":\"1\",\"question\":\"?\",\"outcomes\":\"broken\",\"clobTokenIds\":\"[]\"}]}");
    assertThat(discover()).isEmpty();
  }

  @Test
  void readsOrderBooks() {
    server.reply(
        200,
        """
        [{"asset_id":"111","timestamp":"1798584413571",
          "bids":[{"price":"0.01","size":"100"},{"price":"0.51","size":"56467.904693"}],
          "asks":[{"price":"0.99","size":"5"},{"price":"0.52","size":"20"}]}]\
        """);
    OrderBook book = adapter.fetchOrderBooks(List.of(new MarketRef("42", "111", null))).get("42");
    assertThat(book.bestBid().orElseThrow().size()).isEqualByComparingTo("56467.904693");
    assertThat(book.bestAsk().orElseThrow().price()).isEqualByComparingTo("0.52");
    assertThat(server.requests).containsExactly("POST /books");
  }

  @Test
  void readsHistory() {
    server.reply(
        200,
        """
        {"data":[{"timestamp":1797980400,"price":0.15,"resolution_seconds":1800}],
         "pagination":{"has_more":false,"next_cursor":null}}\
        """);
    assertThat(
            adapter.fetchHistory(
                new MarketRef("42", "111", null), HistoryRange.WEEK, Instant.EPOCH))
        .singleElement()
        .satisfies(p -> assertThat(p.price()).isEqualByComparingTo("0.15"));
    assertThat(server.requests.getFirst()).contains("token_id=111", "interval=1w");
  }

  @Test
  void listsOnlyMarketsThatWereReallyDecidedSinceThen() {
    server.reply(
        200,
        market(
            """
            "closed":true,"umaResolutionStatus":"resolved","resolutionStatus":"resolved",
            "outcomePrices":"[\\"1\\", \\"0\\"]","closedTime":"2026-12-20 01:02:03.5+00"\
            """));
    assertThat(adapter.fetchFinished(Instant.parse("2026-12-10T00:00:00Z"))).hasSize(1);
    assertThat(adapter.fetchFinished(Instant.parse("2026-12-21T00:00:00Z"))).isEmpty();
    assertThat(server.requests.getFirst())
        .contains("closed=true", "end_date_min=2026-12-10T00:00:00Z");
  }
}
