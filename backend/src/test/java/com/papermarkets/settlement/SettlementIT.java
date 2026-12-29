package com.papermarkets.settlement;

import static com.papermarkets.support.Exchange.order;
import static com.papermarkets.support.Exchange.trade;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.papermarkets.FakeExchange;
import com.papermarkets.IntegrationTest;
import com.papermarkets.support.Exchange;
import com.papermarkets.support.TestUser;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class SettlementIT {

  @Autowired MockMvc mvc;
  @Autowired Exchange exchange;
  @Autowired FakeExchange polymarket;
  @Autowired SettlementService settlement;
  @Autowired JdbcClient jdbc;

  @AfterEach
  void bringExchangeBack() {
    polymarket.down = false;
  }

  private long payoutsOf(long market) {
    return jdbc.sql("SELECT count(*) FROM payouts WHERE market_id = ?")
        .param(market)
        .query(Long.class)
        .single();
  }

  private void assertEveryBalanceEqualsItsLedger() {
    assertThat(
            jdbc.sql(
                    """
                    SELECT count(*) FROM accounts a WHERE a.balance <>
                      (SELECT sum(amount) FROM ledger_entries l WHERE l.account_id = a.id)
                    """)
                .query(Long.class)
                .single())
        .isZero();
  }

  @Test
  void paysWinnersOneCreditAndLosersNothing() throws Exception {
    TestUser winner = TestUser.signUp(mvc);
    TestUser loser = TestUser.signUp(mvc);
    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    trade(winner, order(market, "YES", "BUY", "100", "0.42")).andExpect(status().isCreated());
    trade(loser, order(market, "NO", "BUY", "100", "0.60")).andExpect(status().isCreated());
    exchange.resolve(market, "1");
    settlement.run();
    settlement.run();

    winner
        .get("/api/v1/portfolio")
        .andExpect(jsonPath("$.cash").value(10058.0))
        .andExpect(jsonPath("$.equity").value(10058.0))
        .andExpect(jsonPath("$.realizedPnl").value(58.0));
    loser
        .get("/api/v1/portfolio")
        .andExpect(jsonPath("$.cash").value(9940.0))
        .andExpect(jsonPath("$.realizedPnl").value(-60.0));
    winner.get("/api/v1/portfolio/positions").andExpect(jsonPath("$.items", hasSize(0)));
    winner
        .get("/api/v1/portfolio/payouts")
        .andExpect(jsonPath("$.items", hasSize(1)))
        .andExpect(jsonPath("$.items[0].amount").value(100.0));
    assertThat(payoutsOf(market)).isEqualTo(2);
    assertEveryBalanceEqualsItsLedger();
  }

  @Test
  void splitsAFractionalResult() throws Exception {
    TestUser user = TestUser.signUp(mvc);
    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    trade(user, order(market, "YES", "BUY", "10", "0.42")).andExpect(status().isCreated());
    trade(user, order(market, "NO", "BUY", "10", "0.60")).andExpect(status().isCreated());
    exchange.resolve(market, "0.3");
    settlement.run();
    // 10 x 0.3 for Yes and 10 x 0.7 for No.
    user.get("/api/v1/portfolio").andExpect(jsonPath("$.cash").value(9999.8));
  }

  @Test
  void waitsWhileTheMarketIsOnlyClosedOrTheExchangeIsDown() throws Exception {
    TestUser user = TestUser.signUp(mvc);
    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    trade(user, order(market, "YES", "BUY", "10", "0.42")).andExpect(status().isCreated());
    exchange.close(market);
    settlement.run();
    exchange.resolve(market, "1");
    polymarket.down = true;
    settlement.run();
    assertThat(payoutsOf(market)).isZero();
    polymarket.down = false;
    settlement.run();
    assertThat(payoutsOf(market)).isEqualTo(1);
  }

  @Test
  void parallelRunsAndTradesPayEveryoneExactlyOnce() throws Exception {
    long market = exchange.listMarket("0.40", "100000", "0.42", "100000");
    List<TestUser> users = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      TestUser user = TestUser.signUp(mvc);
      trade(user, order(market, "YES", "BUY", "100", "0.42")).andExpect(status().isCreated());
      users.add(user);
    }
    exchange.resolve(market, "1");
    List<Future<?>> work = new ArrayList<>();
    try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
      for (int i = 0; i < 6; i++) {
        work.add(pool.submit(settlement::run));
      }
      for (TestUser user : users) {
        work.add(pool.submit(() -> trade(user, order(market, "YES", "BUY", "10", "0.42"))));
      }
    }
    for (Future<?> f : work) {
      f.get();
    }
    settlement.run();
    assertThat(payoutsOf(market)).isEqualTo(5);
    // A late trade either got in before the payout and was paid too, or was refused.
    for (TestUser user : users) {
      BigDecimal shares =
          jdbc.sql(
                  """
                  SELECT sum(t.quantity) - sum(DISTINCT p.quantity) FROM trades t
                  JOIN users u ON u.id = t.user_id
                  JOIN payouts p ON p.user_id = u.id AND p.market_id = t.market_id
                  WHERE u.username = ?
                  """)
              .param(user.name)
              .query(BigDecimal.class)
              .single();
      assertThat(shares).isZero();
    }
    assertEveryBalanceEqualsItsLedger();
  }
}
