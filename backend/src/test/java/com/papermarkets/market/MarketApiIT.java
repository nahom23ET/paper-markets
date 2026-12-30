package com.papermarkets.market;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.papermarkets.FakeExchange;
import com.papermarkets.IntegrationTest;
import com.papermarkets.MutableClock;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
class MarketApiIT {

  @Autowired MockMvc mvc;
  @Autowired MarketSyncService sync;
  @Autowired PriceStreamService stream;
  @Autowired FakeExchange polymarket;
  @Autowired FakeExchange kalshi;
  @Autowired MutableClock clock;
  @Autowired JdbcClient jdbc;

  @AfterEach
  void bringExchangesBack() {
    polymarket.down = false;
    kalshi.down = false;
  }

  private long idOf(String externalId) {
    return jdbc.sql("SELECT id FROM markets WHERE external_id = ?")
        .param(externalId)
        .query(Long.class)
        .single();
  }

  private String statusOf(String externalId) {
    return jdbc.sql("SELECT status FROM markets WHERE external_id = ?")
        .param(externalId)
        .query(String.class)
        .single();
  }

  @Test
  void searchesFiltersSortsAndPages() throws Exception {
    polymarket.list("Zebra race: 50% faster", Category.SPORTS, "30");
    polymarket.list("Zebra race: 5000 faster", Category.SPORTS, "20");
    kalshi.list("Zebra race weather", Category.CLIMATE, "10");
    sync.sync(MarketSource.POLYMARKET);
    sync.sync(MarketSource.KALSHI);

    mvc.perform(get("/api/v1/markets").param("q", "zebra RACE").param("size", "2"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalItems").value(3))
        .andExpect(jsonPath("$.totalPages").value(2))
        .andExpect(jsonPath("$.items[*].volume24h", contains(30.0, 20.0)));
    // The percent sign is text here, not a wildcard.
    mvc.perform(get("/api/v1/markets").param("q", "race: 50%"))
        .andExpect(jsonPath("$.items", hasSize(1)));
    mvc.perform(get("/api/v1/markets").param("q", "zebra").param("category", "CLIMATE"))
        .andExpect(jsonPath("$.items[*].source", contains("KALSHI")));
    mvc.perform(get("/api/v1/markets").param("q", "zebra").param("source", "POLYMARKET"))
        .andExpect(jsonPath("$.items", hasSize(2)));
    mvc.perform(get("/api/v1/markets").param("q", "zebra").param("sort", "CLOSING"))
        .andExpect(jsonPath("$.items", hasSize(3)));
  }

  @Test
  void listsSportsAndFiltersByThem() throws Exception {
    polymarket.list("Yak final", "Yak final", Category.SPORTS, Sport.RUGBY, null, "0.40");
    polymarket.list("Yak chess", "Yak chess", Category.SPORTS, Sport.CHESS, null, "0.40");
    sync.sync(MarketSource.POLYMARKET);

    mvc.perform(get("/api/v1/markets/sports"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[*].sport", hasItems("RUGBY", "CHESS")))
        .andExpect(jsonPath("$[?(@.sport == 'RUGBY')].openMarkets", contains(1)));
    mvc.perform(get("/api/v1/markets").param("q", "yak").param("sport", "RUGBY"))
        .andExpect(jsonPath("$.items[*].title", contains("Yak final")));
    mvc.perform(get("/api/v1/markets").param("sport", "NOPE")).andExpect(status().isBadRequest());
  }

  @Test
  void hotPicksAreMixedUndecidedAndNeverRepeatAPicture() throws Exception {
    String[][] listed = {
      {"Game 1", "Game 1", "SPORTS", "a", "0.50"},
      {"Game 1 spread", "Game 1", "SPORTS", "b", "0.50"},
      {"Game 2", "Game 2", "SPORTS", "a", "0.50"},
      {"Decided", "Decided", "POLITICS", "c", "0.99"},
      {"No picture", "No picture", "POLITICS", null, "0.50"},
      {"Game 3", "Game 3", "SPORTS", "d", "0.40"},
      {"Game 4", "Game 4", "SPORTS", "e", "0.40"},
      {"Vote", "Vote", "POLITICS", "f", "0.30"},
      {"Coin", "Coin", "CRYPTO", "g", "0.20"},
      {"Film", "Film", "CULTURE", "h", "0.10"},
    };
    for (String[] m : listed) {
      String image = m[3] == null ? null : "https://example.com/" + m[3] + ".png";
      polymarket.list(m[0], m[1], Category.valueOf(m[2]), null, image, m[4]);
    }
    sync.sync(MarketSource.POLYMARKET);

    String json =
        mvc.perform(get("/api/v1/markets/hot"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(5)))
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(json).contains("Vote", "Coin", "Film").doesNotContain("Decided", "No picture");
    List<String> pictures = JsonPath.read(json, "$[*].imageUrl");
    assertThat(pictures).doesNotHaveDuplicates().doesNotContainNull();
    List<String> sports = JsonPath.read(json, "$[?(@.category == 'SPORTS')].title");
    assertThat(sports).hasSize(2);
  }

  @Test
  void marketsAboutAWholeGameBorrowTheLogosOfBothTeams() {
    String game = "26DEC30ZZAZZB";
    kalshi.listGame("KXNBAGAME-" + game + "-ZZB", Sport.BASKETBALL, "https://k/b.webp");
    kalshi.listGame("KXNBAGAME-" + game + "-ZZA", Sport.BASKETBALL, "https://k/a.webp");
    kalshi.listGame("KXNBATOTAL-" + game + "-192", Sport.BASKETBALL, null);
    kalshi.listGame("KXNBASPREAD-" + game + "-ZZB3", Sport.BASKETBALL, "https://k/b.webp");
    kalshi.listGame("KXNFLTOTAL-" + game + "-40", Sport.FOOTBALL, null);
    for (int run = 0; run < 2; run++) {
      sync.sync(MarketSource.KALSHI);
      assertThat(logosOf("KXNBATOTAL-" + game + "-192"))
          .containsExactly("https://k/a.webp", "https://k/b.webp");
      assertThat(logosOf("KXNBASPREAD-" + game + "-ZZB3"))
          .containsExactly("https://k/b.webp", null);
      assertThat(logosOf("KXNFLTOTAL-" + game + "-40")).containsExactly(null, null);
    }
  }

  private List<String> logosOf(String externalId) {
    return jdbc.sql("SELECT logo_url, other_logo_url FROM markets WHERE external_id = ?")
        .param(externalId)
        .query((row, i) -> Arrays.asList(row.getString(1), row.getString(2)))
        .single();
  }

  @Test
  void deletesOldFinishedMarketsOnlyWhenNobodyTradedThem() {
    String old = polymarket.list("Forgotten", Category.OTHER, "1");
    String traded = polymarket.list("Traded", Category.OTHER, "1");
    String recent = polymarket.list("Recent", Category.OTHER, "1");
    sync.sync(MarketSource.POLYMARKET);
    List.of(old, traded, recent).forEach(id -> polymarket.resolve(id, "1"));
    sync.sync(MarketSource.POLYMARKET);
    jdbc.sql(
            "UPDATE markets SET resolved_at = now() - interval '40 days' WHERE external_id IN (?, ?)")
        .params(old, traded)
        .update();
    jdbc.sql("INSERT INTO practice_markets (market_id) VALUES (?)").param(idOf(traded)).update();

    sync.deleteForgotten();

    assertThat(count(old)).isZero();
    assertThat(count(traded)).isOne();
    assertThat(count(recent)).isOne();
  }

  private int count(String externalId) {
    return jdbc.sql("SELECT count(*) FROM markets WHERE external_id = ?")
        .param(externalId)
        .query(Integer.class)
        .single();
  }

  @Test
  void rejectsBadParametersWithAProblemDocument() throws Exception {
    mvc.perform(get("/api/v1/markets").param("size", "1000"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    mvc.perform(get("/api/v1/markets").param("category", "' OR 1=1 --"))
        .andExpect(status().isBadRequest());
    mvc.perform(get("/api/v1/markets/999999999"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
  }

  @Test
  void oneExchangeBeingDownKeepsItsDataAndTheOthers() {
    String poly = polymarket.list("Outage test A", Category.OTHER, "5");
    String kal = kalshi.list("Outage test B", Category.OTHER, "5");
    sync.sync(MarketSource.POLYMARKET);
    polymarket.down = true;
    sync.sync(MarketSource.POLYMARKET);
    sync.sync(MarketSource.KALSHI);
    assertThat(statusOf(poly)).isEqualTo("OPEN");
    assertThat(statusOf(kal)).isEqualTo("OPEN");
  }

  @Test
  void aResolvedMarketNeverChangesAgain() {
    String id = kalshi.list("Final answer", Category.OTHER, "5");
    kalshi.resolve(id, "1");
    sync.sync(MarketSource.KALSHI);
    assertThat(statusOf(id)).isEqualTo("RESOLVED");
    kalshi.resolve(id, "0");
    sync.sync(MarketSource.KALSHI);
    assertThat(
            jdbc.sql("SELECT yes_payout FROM markets WHERE external_id = ?")
                .param(id)
                .query(java.math.BigDecimal.class)
                .single())
        .isEqualByComparingTo("1");
  }

  @Test
  void servesACachedBookAndMarksItStaleDuringAnOutage() throws Exception {
    String external = polymarket.list("Book test", Category.OTHER, "5");
    polymarket.setBook(external, "0.40", "10", "0.42", "20");
    sync.sync(MarketSource.POLYMARKET);
    String url = "/api/v1/markets/" + idOf(external) + "/book";

    int before = polymarket.bookCalls.get();
    for (int i = 0; i < 3; i++) {
      mvc.perform(get(url))
          .andExpect(jsonPath("$.stale").value(false))
          .andExpect(jsonPath("$.asks[0].price").value(0.42));
    }
    assertThat(polymarket.bookCalls.get() - before).isEqualTo(1);

    polymarket.down = true;
    clock.advance(Duration.ofSeconds(11));
    mvc.perform(get(url)).andExpect(status().isOk()).andExpect(jsonPath("$.stale").value(true));
  }

  @Test
  void aBookThatWasNeverSeenIsUnavailable() throws Exception {
    String external = polymarket.list("No book", Category.OTHER, "5");
    sync.sync(MarketSource.POLYMARKET);
    mvc.perform(get("/api/v1/markets/" + idOf(external) + "/book"))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("QUOTE_UNAVAILABLE"));
  }

  @Test
  void streamsAPriceOnlyWhenItChanges() throws Exception {
    String external = polymarket.list("Stream test", Category.OTHER, "5");
    polymarket.setBook(external, "0.40", "10", "0.42", "20");
    sync.sync(MarketSource.POLYMARKET);
    MvcResult result =
        mvc.perform(get("/api/v1/stream/prices").param("marketIds", "" + idOf(external)))
            .andExpect(request().asyncStarted())
            .andReturn();
    stream.publishChanges();
    stream.publishChanges();
    polymarket.setBook(external, "0.45", "10", "0.47", "20");
    stream.publishChanges();

    String sent = result.getResponse().getContentAsString();
    assertThat(sent.split("event:quote", -1)).hasSize(3);
    assertThat(sent).contains("\"yesBid\":0.40", "\"yesBid\":0.45");
  }

  @Test
  void limitsHowManyMarketsOneStreamMayWatch() throws Exception {
    String ids =
        java.util.stream.LongStream.rangeClosed(1, PriceStreamService.MAX_MARKETS_PER_STREAM + 1)
            .mapToObj(Long::toString)
            .collect(java.util.stream.Collectors.joining(","));
    mvc.perform(get("/api/v1/stream/prices").param("marketIds", ids))
        .andExpect(status().isBadRequest());
  }

  @Test
  void oneAddressCannotTakeAllStreams() throws Exception {
    long id = 987_654;
    for (int i = 0; i <= PriceStreamService.MAX_STREAMS_PER_ADDRESS; i++) {
      mvc.perform(
              get("/api/v1/stream/prices")
                  .param("marketIds", "" + id)
                  .with(r -> {
                    r.setRemoteAddr("203.0.113.9");
                    return r;
                  }))
          .andExpect(
              i < PriceStreamService.MAX_STREAMS_PER_ADDRESS
                  ? request().asyncStarted()
                  : status().isTooManyRequests());
    }
    mvc.perform(get("/api/v1/stream/prices").param("marketIds", "" + id))
        .andExpect(request().asyncStarted());
  }
}
