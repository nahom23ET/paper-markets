package com.papermarkets.market;

import static com.papermarkets.support.Exchange.order;
import static com.papermarkets.support.Exchange.trade;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.papermarkets.IntegrationTest;
import com.papermarkets.support.Exchange;
import com.papermarkets.support.TestUser;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

/** A computer clock can be set back. Data from "the future" must not count as fresh forever. */
@IntegrationTest
class ClockIT {

  @Autowired MockMvc mvc;
  @Autowired Exchange exchange;
  @Autowired JdbcClient jdbc;
  @Autowired MarketRepository markets;

  private long market;

  @BeforeEach
  void lastUpdateLooksLikeTheFuture() {
    market = exchange.listMarket("0.40", "500", "0.42", "500");
    exchange.setBook(market, "0.40", "500", "0.42", "500");
    jdbc.sql(
            """
            UPDATE markets SET synced_at = now() + interval '8 hours',
                quoted_at = now() + interval '8 hours' WHERE id = ?
            """)
        .param(market)
        .update();
  }

  @Test
  void aNewQuoteStillReplacesTheOldOne() {
    exchange.setBook(market, "0.70", "500", "0.72", "500");
    assertThat(markets.findById(market).orElseThrow().getYesBid()).isEqualByComparingTo("0.70");
    assertThat(
            jdbc.sql("SELECT quoted_at <= now() FROM markets WHERE id = ?")
                .param(market)
                .query(Boolean.class)
                .single())
        .isTrue();
  }

  @Test
  void aClosedMarketIsNoticedBeforeATrade() throws Exception {
    exchange.close(market);
    trade(TestUser.signUp(mvc), order(market, "YES", "BUY", "10", "0.42"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("MARKET_CLOSED"));
  }

  @Test
  void theMarketIsRefreshedAgain() {
    assertThat(
            markets.findStale(
                MarketSource.POLYMARKET,
                Instant.EPOCH,
                Instant.now().plusSeconds(60),
                Limit.of(1000)))
        .anyMatch(m -> m.getId() == market);
  }
}
