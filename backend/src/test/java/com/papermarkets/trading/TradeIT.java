package com.papermarkets.trading;

import static com.papermarkets.support.Exchange.order;
import static com.papermarkets.support.Exchange.trade;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.papermarkets.FakeExchange;
import com.papermarkets.IntegrationTest;
import com.papermarkets.MutableClock;
import com.papermarkets.support.Csrf;
import com.papermarkets.support.Exchange;
import com.papermarkets.support.TestUser;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class TradeIT {

  @Autowired MockMvc mvc;
  @Autowired Exchange exchange;
  @Autowired FakeExchange polymarket;
  @Autowired MutableClock clock;
  @Autowired JdbcClient jdbc;

  private TestUser user;

  @BeforeEach
  void newUser() throws Exception {
    user = TestUser.signUp(mvc);
  }

  @AfterEach
  void bringExchangeBack() {
    polymarket.down = false;
  }

  private BigDecimal balance() {
    return jdbc.sql(
            """
            SELECT a.balance FROM accounts a JOIN users u ON u.id = a.user_id
            WHERE u.username = ? AND a.kind = 'MAIN'
            """)
        .param(user.name)
        .query(BigDecimal.class)
        .single();
  }

  private void assertBalanceEqualsLedger() {
    BigDecimal ledger =
        jdbc.sql(
                """
                SELECT sum(l.amount) FROM ledger_entries l JOIN accounts a ON a.id = l.account_id
                JOIN users u ON u.id = a.user_id WHERE u.username = ? AND a.kind = 'MAIN'
                """)
            .param(user.name)
            .query(BigDecimal.class)
            .single();
    assertThat(balance()).isEqualByComparingTo(ledger);
  }

  private long tradeCount() {
    return jdbc.sql(
            "SELECT count(*) FROM trades t JOIN users u ON u.id = t.user_id WHERE u.username = ?")
        .param(user.name)
        .query(Long.class)
        .single();
  }

  @Test
  void buysYesAtTheAskAndSellsItAtTheBid() throws Exception {
    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    trade(user, order(market, "YES", "BUY", "100", "0.42"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.price").value(0.42))
        .andExpect(jsonPath("$.amount").value(42.0));
    assertThat(balance()).isEqualByComparingTo("9958");
    trade(user, order(market, "YES", "SELL", "40", "0.40"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.amount").value(16.0))
        .andExpect(jsonPath("$.realizedPnl").value(-0.8));
    assertThat(balance()).isEqualByComparingTo("9974");
    assertBalanceEqualsLedger();
    user.get("/api/v1/portfolio/positions?marketId=" + market)
        .andExpect(jsonPath("$.items[0].quantity").value(60.0))
        .andExpect(jsonPath("$.items[0].cost").value(25.2));
  }

  @Test
  void buysNoAtOneMinusTheYesBid() throws Exception {
    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    trade(user, order(market, "NO", "BUY", "10", "0.60"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.price").value(0.6))
        .andExpect(jsonPath("$.amount").value(6.0));
  }

  @Test
  void fillsOnlyTheSizeShownAndRemembersWhatWasTaken() throws Exception {
    long market = exchange.listMarket("0.40", "500", "0.42", "30");
    trade(user, order(market, "YES", "BUY", "20", "0.42"))
        .andExpect(jsonPath("$.quantity").value(20.0));
    trade(user, order(market, "YES", "BUY", "20", "0.42"))
        .andExpect(jsonPath("$.quantity").value(10.0))
        .andExpect(jsonPath("$.requestedQuantity").value(20.0));
    trade(user, order(market, "YES", "BUY", "20", "0.42"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("NO_LIQUIDITY"));
    // Another trader still sees the whole level.
    trade(TestUser.signUp(mvc), order(market, "YES", "BUY", "30", "0.42"))
        .andExpect(jsonPath("$.quantity").value(30.0));
  }

  @Test
  void refusesAWorsePriceAndTakesABetterOne() throws Exception {
    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    exchange.setBook(market, "0.44", "500", "0.46", "500");
    trade(user, order(market, "YES", "BUY", "10", "0.42"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PRICE_MOVED"));
    exchange.setBook(market, "0.36", "500", "0.38", "500");
    trade(user, order(market, "YES", "BUY", "10", "0.42"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.price").value(0.38));
  }

  @Test
  void refusesAStaleQuote() throws Exception {
    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    exchange.setBook(market, "0.40", "500", "0.42", "500");
    polymarket.down = true;
    clock.advance(Duration.ofSeconds(11));
    trade(user, order(market, "YES", "BUY", "10", "0.42"))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("STALE_QUOTE"));
    assertThat(balance()).isEqualByComparingTo("10000");
  }

  @Test
  void aClockThatWasSetBackDoesNotMakeAnOldQuoteFresh() throws Exception {
    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    exchange.setBook(market, "0.40", "500", "0.42", "500");
    polymarket.down = true;
    clock.advance(Duration.ofHours(-1));
    try {
      trade(user, order(market, "YES", "BUY", "10", "0.42"))
          .andExpect(jsonPath("$.code").value("STALE_QUOTE"));
    } finally {
      clock.advance(Duration.ofHours(1));
    }
  }

  @Test
  void noticesThatTheMarketClosedSinceTheLastSync() throws Exception {
    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    exchange.close(market);
    clock.advance(Duration.ofSeconds(61));
    trade(user, order(market, "YES", "BUY", "10", "0.42"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("MARKET_CLOSED"));
  }

  @Test
  void aRetryReturnsTheFirstTradeEvenAfterTheMarketClosed() throws Exception {
    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    String key = UUID.randomUUID().toString();
    String order = order(market, "YES", "BUY", "10", "0.42");
    String first =
        trade(user, key, order)
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    exchange.close(market);
    exchange.refresh(market);
    trade(user, key, order).andExpect(status().isOk());
    assertThat(tradeCount()).isEqualTo(1);
    assertThat(first).contains("\"quantity\":10");
    trade(user, key, order(market, "YES", "BUY", "11", "0.42"))
        .andExpect(status().isUnprocessableContent())
        .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
    // The same key from somebody else is their own.
    trade(TestUser.signUp(mvc), key, order).andExpect(jsonPath("$.code").value("MARKET_CLOSED"));
  }

  @Test
  void simultaneousRetriesTradeOnce() throws Exception {
    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    String key = UUID.randomUUID().toString();
    List<Integer> statuses =
        together(12, () -> trade(user, key, order(market, "YES", "BUY", "10", "0.42")));
    assertThat(statuses).containsOnlyOnce(201).filteredOn(s -> s == 200).hasSize(11);
    assertThat(balance()).isEqualByComparingTo("9995.8");
    assertBalanceEqualsLedger();
  }

  @Test
  void simultaneousTradesCannotOverspend() throws Exception {
    long market = exchange.listMarket("0.40", "1000000", "0.50", "1000000");
    // Each costs 3,000 credits, so only three fit into 10,000.
    List<Integer> statuses =
        together(10, () -> trade(user, order(market, "YES", "BUY", "6000", "0.50")));
    assertThat(statuses).filteredOn(s -> s == 201).hasSize(3);
    assertThat(statuses).filteredOn(s -> s == 409).hasSize(7);
    assertThat(balance()).isEqualByComparingTo("1000");
    assertBalanceEqualsLedger();
  }

  @Test
  void simultaneousSalesCannotOversell() throws Exception {
    long market = exchange.listMarket("0.40", "1000000", "0.42", "1000000");
    trade(user, order(market, "NO", "BUY", "100", "0.60")).andExpect(status().isCreated());
    List<Integer> statuses =
        together(8, () -> trade(user, order(market, "NO", "SELL", "40", "0.58")));
    assertThat(statuses).filteredOn(s -> s == 201).hasSize(2);
    assertBalanceEqualsLedger();
  }

  @Test
  void validatesInputAndNeedsALogin() throws Exception {
    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    trade(user, order(market, "YES", "BUY", "-5", "0.42"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.quantity").exists());
    trade(user, order(market, "YES", "BUY", "0.001", "0.42")).andExpect(status().isBadRequest());
    trade(user, order(market, "YES", "BUY", "5", "1")).andExpect(status().isBadRequest());
    trade(user, order(market, "MAYBE", "BUY", "5", "0.42")).andExpect(status().isBadRequest());
    trade(user, "short", order(market, "YES", "BUY", "5", "0.42"))
        .andExpect(status().isBadRequest());
    user.post("/api/v1/trades", order(market, "YES", "BUY", "5", "0.42"))
        .andExpect(status().isBadRequest());
    trade(user, order(market, "YES", "SELL", "5", "0.40"))
        .andExpect(jsonPath("$.code").value("INSUFFICIENT_SHARES"));
    mvc.perform(
            post("/api/v1/trades")
                .with(Csrf.token())
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(order(market, "YES", "BUY", "5", "0.42")))
        .andExpect(status().isUnauthorized());
    assertThat(tradeCount()).isZero();
  }

  private interface Request {
    org.springframework.test.web.servlet.ResultActions send() throws Exception;
  }

  private static List<Integer> together(int times, Request request) throws Exception {
    Callable<Integer> call = () -> request.send().andReturn().getResponse().getStatus();
    try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
      return pool.invokeAll(Collections.nCopies(times, call)).stream()
          .map(f -> f.resultNow())
          .toList();
    }
  }
}
