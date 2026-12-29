package com.papermarkets.market;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.papermarkets.FakeExchange;
import com.papermarkets.IntegrationTest;
import com.papermarkets.MutableClock;
import java.time.Duration;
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
