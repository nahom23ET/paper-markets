package com.papermarkets.portfolio;

import static com.papermarkets.support.Exchange.order;
import static com.papermarkets.support.Exchange.trade;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.papermarkets.IntegrationTest;
import com.papermarkets.support.Exchange;
import com.papermarkets.support.TestUser;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class PortfolioIT {

  @Autowired MockMvc mvc;
  @Autowired Exchange exchange;
  @Autowired JdbcClient jdbc;
  @Autowired AccountHistoryService history;

  @Test
  void valuesPositionsAtWhatTheyCouldBeSoldFor() throws Exception {
    TestUser user = TestUser.signUp(mvc);
    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    trade(user, order(market, "YES", "BUY", "100", "0.42")).andExpect(status().isCreated());
    trade(user, order(market, "NO", "BUY", "50", "0.60")).andExpect(status().isCreated());
    trade(user, order(market, "YES", "SELL", "50", "0.40")).andExpect(status().isCreated());

    // The listed quote is 0.40 / 0.42, so Yes sells at 0.40 and No at 0.58.
    user.get("/api/v1/portfolio/positions")
        .andExpect(jsonPath("$.items[*].outcome", contains("NO", "YES")))
        .andExpect(jsonPath("$.items[0].markPrice").value(0.58))
        .andExpect(jsonPath("$.items[0].value").value(29.0))
        .andExpect(jsonPath("$.items[0].unrealizedPnl").value(-1.0))
        .andExpect(jsonPath("$.items[1].averagePrice").value(0.42))
        .andExpect(jsonPath("$.items[1].value").value(20.0));
    user.get("/api/v1/portfolio")
        .andExpect(jsonPath("$.cash").value(9948.0))
        .andExpect(jsonPath("$.positionsValue").value(49.0))
        .andExpect(jsonPath("$.equity").value(9997.0))
        .andExpect(jsonPath("$.unrealizedPnl").value(-2.0))
        .andExpect(jsonPath("$.realizedPnl").value(-1.0));
  }

  @Test
  void aFreshBookBeatsTheSlowerMarketFeed() throws Exception {
    TestUser user = TestUser.signUp(mvc);
    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    trade(user, order(market, "YES", "BUY", "100", "0.42")).andExpect(status().isCreated());
    exchange.setBook(market, "0.70", "500", "0.72", "500");
    // The feed still says 0.40 / 0.42.
    exchange.refresh(market);
    user.get("/api/v1/portfolio/positions")
        .andExpect(jsonPath("$.items[0].markPrice").value(0.7))
        .andExpect(jsonPath("$.items[0].unrealizedPnl").value(28.0));
  }

  @Test
  void aClosedMarketKeepsItsLastPriceUntilTheResult() throws Exception {
    TestUser user = TestUser.signUp(mvc);
    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    trade(user, order(market, "YES", "BUY", "100", "0.42")).andExpect(status().isCreated());
    exchange.close(market);
    exchange.refresh(market);
    user.get("/api/v1/portfolio/positions")
        .andExpect(jsonPath("$.items[0].marketStatus").value("CLOSED"))
        .andExpect(jsonPath("$.items[0].markPrice").value(0.41));
  }

  @Test
  void pagesTheHistoryNewestFirst() throws Exception {
    TestUser user = TestUser.signUp(mvc);
    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    for (String quantity : new String[] {"1", "2", "3"}) {
      trade(user, order(market, "YES", "BUY", quantity, "0.42")).andExpect(status().isCreated());
    }
    user.get("/api/v1/portfolio/trades?size=2")
        .andExpect(jsonPath("$.items[*].quantity", contains(3.0, 2.0)))
        .andExpect(jsonPath("$.totalPages").value(2));
    user.get("/api/v1/portfolio/trades?size=2&page=1")
        .andExpect(jsonPath("$.items[*].quantity", contains(1.0)));
  }

  @Test
  void nobodySeesSomebodyElse() throws Exception {
    TestUser owner = TestUser.signUp(mvc);
    TestUser other = TestUser.signUp(mvc);
    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    trade(owner, order(market, "YES", "BUY", "10", "0.42")).andExpect(status().isCreated());
    long ownerId =
        jdbc.sql("SELECT id FROM users WHERE username = ?")
            .param(owner.name)
            .query(Long.class)
            .single();
    // Asking for the owner by id changes nothing: only the session decides.
    for (String path : new String[] {"positions", "trades", "payouts"}) {
      other
          .get("/api/v1/portfolio/" + path + "?userId=" + ownerId + "&user=" + owner.name)
          .andExpect(jsonPath("$.items", hasSize(0)));
      mvc.perform(get("/api/v1/portfolio/" + path)).andExpect(status().isUnauthorized());
    }
    other.get("/api/v1/portfolio?userId=" + ownerId).andExpect(jsonPath("$.cash").value(10000.0));
  }

  private void remember(TestUser user, String age, String value) {
    jdbc.sql(
            """
            INSERT INTO account_snapshots (user_id, taken_at, value)
            SELECT id, now() - CAST(? AS interval), CAST(? AS numeric) FROM users WHERE username = ?
            """)
        .params(age, value, user.name)
        .update();
  }

  @Test
  void drawsTheAccountValueFromTheStartUntilNow() throws Exception {
    TestUser user = TestUser.signUp(mvc);
    user.get("/api/v1/portfolio/history")
        .andExpect(jsonPath("$[*].value", contains(10000.0, 10000.0)));
    history.takeSnapshots();
    // Nothing is stored for an account that never traded.
    user.get("/api/v1/portfolio/history").andExpect(jsonPath("$", hasSize(2)));

    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    trade(user, order(market, "YES", "BUY", "100", "0.42")).andExpect(status().isCreated());
    history.takeSnapshots();
    exchange.setBook(market, "0.70", "500", "0.72", "500");
    user.get("/api/v1/portfolio/history")
        .andExpect(jsonPath("$[*].value", contains(10000.0, 9998.0, 10028.0)));

    TestUser other = TestUser.signUp(mvc);
    other.get("/api/v1/portfolio/history").andExpect(jsonPath("$", hasSize(2)));
    mvc.perform(get("/api/v1/portfolio/history")).andExpect(status().isUnauthorized());
  }

  @Test
  void thinsOutOldValuesAndKeepsNewOnes() throws Exception {
    TestUser user = TestUser.signUp(mvc);
    for (int minutes = 0; minutes < 60; minutes += 15) {
      remember(user, minutes + " minutes", "10001");
      remember(user, "3 days " + minutes + " minutes", "10002");
      remember(user, "70 days " + minutes + " minutes", "10003");
    }
    history.thinOut();
    history.thinOut();
    record Kept(BigDecimal value, long n) {}
    var kept =
        jdbc.sql(
                """
                SELECT value, count(*) AS n FROM account_snapshots s JOIN users u ON u.id = s.user_id
                WHERE username = ? GROUP BY value ORDER BY value
                """)
            .param(user.name)
            .query(Kept.class)
            .list();
    // An hour of values touches one or two clock hours, and one or two days.
    assertThat(kept.get(0).n()).isEqualTo(4);
    assertThat(kept.get(1).n()).isBetween(1L, 2L);
    assertThat(kept.get(2).n()).isBetween(1L, 2L);
  }

  @Test
  void neverSendsMoreThanAFewHundredPoints() throws Exception {
    TestUser user = TestUser.signUp(mvc);
    jdbc.sql(
            """
            INSERT INTO account_snapshots (user_id, taken_at, value)
            SELECT u.id, now() - make_interval(mins => i), 10000 + i
            FROM users u, generate_series(1, 1000) i WHERE username = ?
            """)
        .param(user.name)
        .update();
    user.get("/api/v1/portfolio/history")
        .andExpect(jsonPath("$", hasSize(lessThanOrEqualTo(302))))
        .andExpect(jsonPath("$[0].value").value(10000.0))
        .andExpect(jsonPath("$[1].value").value(11000.0));
  }
}
