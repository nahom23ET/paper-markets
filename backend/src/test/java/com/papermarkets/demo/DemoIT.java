package com.papermarkets.demo;

import static com.papermarkets.support.Exchange.order;
import static com.papermarkets.support.Exchange.trade;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.papermarkets.IntegrationTest;
import com.papermarkets.market.PricePoint;
import com.papermarkets.support.Csrf;
import com.papermarkets.support.Exchange;
import com.papermarkets.support.TestUser;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class DemoIT {

  @Autowired MockMvc mvc;
  @Autowired Exchange exchange;
  @Autowired DemoService demo;
  @Autowired JdbcClient jdbc;

  private long market(String bid, String ask) {
    long id = exchange.listMarket(bid, "500", ask, "500");
    Instant now = Instant.now();
    exchange.setHistory(
        id,
        IntStream.range(0, 100)
            .mapToObj(i ->
                new PricePoint(
                    now.minus(Duration.ofHours(6L * (100 - i))),
                    new BigDecimal("0.20")
                        .add(new BigDecimal("0.006").multiply(new BigDecimal(i)))))
            .toList());
    return id;
  }

  /** The test exchange puts all markets in one event, and the script wants different ones. */
  private void fitForADemo(long id) {
    jdbc.sql(
            """
            UPDATE markets SET event_title = title, volume_total = 9000000,
                opened_at = now() - interval '26 days', closes_at = now() + interval '30 days',
                resolved_at = CASE WHEN status = 'RESOLVED' THEN now() - interval '1 day' END
            WHERE id = ?
            """)
        .param(id)
        .update();
  }

  @BeforeEach
  void writeScript() {
    List<Long> ids = new ArrayList<>();
    for (int i = 0; i < 6; i++) {
      long finished = market("0.40", "0.42");
      exchange.resolve(finished, i % 2 == 0 ? "1" : "0");
      exchange.refresh(finished);
      ids.add(finished);
      ids.add(market("0.40", "0.42"));
    }
    // Last, because listing a market also refreshes the ones before it.
    ids.forEach(this::fitForADemo);
    demo.prepare();
  }

  private TestUser startDemo() throws Exception {
    var response =
        mvc.perform(post("/api/v1/auth/demo").with(Csrf.token()))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.demo").value(true))
            .andExpect(jsonPath("$.username", startsWith("demo-")))
            .andReturn()
            .getResponse();
    String name = JsonPath.read(response.getContentAsString(), "$.username");
    return TestUser.of(mvc, name, response.getCookie("PM_SESSION"));
  }

  @Test
  void hasAPastThatAddsUpLikeAnyOtherAccount() throws Exception {
    TestUser visitor = startDemo();
    record Sums(
        BigDecimal balance,
        BigDecimal ledger,
        BigDecimal cash,
        BigDecimal profit,
        BigDecimal booked) {}
    Sums sums =
        jdbc.sql(
                """
                SELECT a.balance,
                  (SELECT sum(amount) FROM ledger_entries l WHERE l.account_id = a.id) AS ledger,
                  10000 + (SELECT sum(CASE side WHEN 'BUY' THEN -amount ELSE amount END)
                           FROM trades t WHERE t.user_id = u.id)
                        + (SELECT sum(amount) FROM payouts p WHERE p.user_id = u.id) AS cash,
                  (SELECT sum(realized_pnl) FROM positions p WHERE p.user_id = u.id) AS profit,
                  (SELECT COALESCE(sum(realized_pnl), 0) FROM trades t WHERE t.user_id = u.id)
                        + (SELECT sum(realized_pnl) FROM payouts p WHERE p.user_id = u.id) AS booked
                FROM users u JOIN accounts a ON a.user_id = u.id AND a.kind = 'MAIN'
                WHERE u.username = ?
                """)
            .param(visitor.name)
            .query(Sums.class)
            .single();
    assertThat(sums.balance())
        .isEqualByComparingTo(sums.ledger())
        .isEqualByComparingTo(sums.cash());
    assertThat(sums.profit()).isEqualByComparingTo(sums.booked());

    visitor.get("/api/v1/portfolio/positions").andExpect(jsonPath("$.items", hasSize(4)));
    visitor
        .get("/api/v1/portfolio/payouts")
        .andExpect(jsonPath("$.items", hasSize(greaterThan(5))));
    visitor
        .get("/api/v1/portfolio/history")
        .andExpect(jsonPath("$", hasSize(greaterThan(100))))
        .andExpect(jsonPath("$[0].value").value(10000.0));
    visitor.get("/api/v1/analytics").andExpect(jsonPath("$.forecasts", greaterThan(5)));
  }

  @Test
  void isAnAccountOfItsOwnThatCanTrade() throws Exception {
    TestUser one = startDemo();
    TestUser two = startDemo();
    assertThat(one.name).isNotEqualTo(two.name);
    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    trade(one, order(market, "YES", "BUY", "10", "0.42")).andExpect(status().isCreated());
    two.get("/api/v1/portfolio/positions?marketId=" + market)
        .andExpect(jsonPath("$.items", hasSize(0)));
  }

  @Test
  void staysOffTheLeaderboardAndCannotBeLoggedInTo() throws Exception {
    TestUser visitor = startDemo();
    int pages = 0;
    String page;
    do {
      page =
          visitor
              .get("/api/v1/leaderboard?size=100&page=" + pages++)
              .andReturn()
              .getResponse()
              .getContentAsString();
      List<String> names = JsonPath.read(page, "$.items[*].username");
      assertThat(names).noneMatch(name -> name.startsWith("demo-") || name.startsWith("bot-"));
    } while (pages < (int) JsonPath.read(page, "$.totalPages"));
    for (String password : new String[] {"null", "demo password", TestUser.PASSWORD}) {
      mvc.perform(
              post("/api/v1/auth/login")
                  .with(Csrf.token())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(TestUser.credentials(visitor.name, password)))
          .andExpect(status().isUnauthorized());
    }
  }

  @Test
  void needsTheCsrfToken() throws Exception {
    mvc.perform(post("/api/v1/auth/demo")).andExpect(status().isForbidden());
  }
}
