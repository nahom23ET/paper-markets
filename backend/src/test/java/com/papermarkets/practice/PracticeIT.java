package com.papermarkets.practice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.papermarkets.IntegrationTest;
import com.papermarkets.support.Exchange;
import com.papermarkets.support.TestUser;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
class PracticeIT {

  @Autowired MockMvc mvc;
  @Autowired Exchange exchange;
  @Autowired PracticeMarketService practice;
  @Autowired PracticeBots bots;
  @Autowired JdbcClient jdbc;

  private long realMarket;
  private long market;
  private TestUser alice;
  private TestUser bob;

  @BeforeEach
  void openMarket() throws Exception {
    realMarket = exchange.listMarket("0.40", "500", "0.42", "500");
    market =
        jdbc.sql("INSERT INTO practice_markets (market_id) VALUES (?) RETURNING id")
            .param(realMarket)
            .query(Long.class)
            .single();
    alice = TestUser.signUp(mvc);
    bob = TestUser.signUp(mvc);
  }

  /** Holds for every test, whatever it did. */
  @AfterEach
  void nothingAppearedOrDisappeared() {
    record Totals(BigDecimal credits, BigDecimal granted, long pairs) {}
    Totals totals =
        jdbc.sql(
                """
                SELECT (SELECT sum(balance) FROM accounts WHERE kind = 'PRACTICE') AS credits,
                       (SELECT count(*) * 10000 FROM accounts WHERE kind = 'PRACTICE') AS granted,
                       (SELECT sum(open_pairs) FROM practice_markets) AS pairs
                """)
            .query(Totals.class)
            .single();
    assertThat(totals.credits().add(BigDecimal.valueOf(totals.pairs())))
        .isEqualByComparingTo(totals.granted());
    assertThat(
            jdbc.sql(
                    """
                    SELECT count(*) FROM practice_markets p WHERE p.open_pairs <> (
                        SELECT COALESCE(sum(quantity), 0) FROM practice_positions h
                        WHERE h.practice_market_id = p.id AND h.outcome = 'YES')
                      OR p.open_pairs <> (
                        SELECT COALESCE(sum(quantity), 0) FROM practice_positions h
                        WHERE h.practice_market_id = p.id AND h.outcome = 'NO')
                    """)
                .query(Long.class)
                .single())
        .as("markets where Yes shares, No shares and pairs differ")
        .isZero();
    assertThat(
            jdbc.sql(
                    """
                    SELECT count(*) FROM accounts a WHERE a.kind = 'PRACTICE' AND a.reserved <> (
                        SELECT COALESCE(sum(price * remaining), 0) FROM practice_orders o
                        WHERE o.user_id = a.user_id AND o.status = 'OPEN' AND o.side = 'BUY')
                    """)
                .query(Long.class)
                .single())
        .as("accounts whose reservation does not match their open orders")
        .isZero();
  }

  private String order(String outcome, String side, String price, long quantity) {
    return """
    {"practiceMarketId":%d,"outcome":"%s","side":"%s","price":%s,"quantity":%d}
    """
        .formatted(market, outcome, side, price, quantity);
  }

  private ResultActions send(TestUser user, String key, String json) throws Exception {
    return user.send(post("/api/v1/practice/orders").header("Idempotency-Key", key), json);
  }

  private ResultActions place(
      TestUser user, String outcome, String side, String price, long quantity) throws Exception {
    return send(user, UUID.randomUUID().toString(), order(outcome, side, price, quantity));
  }

  private long idOf(ResultActions result) throws Exception {
    Number id = JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
    return id.longValue();
  }

  private BigDecimal column(TestUser user, String column) {
    return jdbc.sql(
            "SELECT "
                + column
                + " FROM accounts a JOIN users u ON u.id = a.user_id"
                + " WHERE a.kind = 'PRACTICE' AND u.username = ?")
        .param(user.name)
        .query(BigDecimal.class)
        .single();
  }

  @Test
  void aYesBuyerAndANoBuyerCreateAPairForOneCredit() throws Exception {
    place(alice, "YES", "BUY", "0.60", 100)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("OPEN"));
    assertThat(column(alice, "reserved")).isEqualByComparingTo("60");
    // Bob would pay up to 0.45, but Alice was first, so he pays 1 - 0.60.
    place(bob, "NO", "BUY", "0.45", 100).andExpect(jsonPath("$.status").value("FILLED"));
    assertThat(column(alice, "balance")).isEqualByComparingTo("9940");
    assertThat(column(alice, "reserved")).isZero();
    assertThat(column(bob, "balance")).isEqualByComparingTo("9960");
    assertThat(column(bob, "reserved")).isZero();
    mvc.perform(get("/api/v1/practice/markets/" + market))
        .andExpect(jsonPath("$.market.openPairs").value(100))
        .andExpect(jsonPath("$.market.lastPrice").value(0.6))
        .andExpect(jsonPath("$.recentFills[0].kind").value("MINT"));
  }

  @Test
  void sharesMoveBetweenUsersAndPairsAreHandedBack() throws Exception {
    TestUser carol = TestUser.signUp(mvc);
    place(alice, "YES", "BUY", "0.60", 100);
    place(bob, "NO", "BUY", "0.40", 100);
    place(alice, "YES", "SELL", "0.70", 40).andExpect(jsonPath("$.status").value("OPEN"));
    place(carol, "YES", "BUY", "0.70", 40).andExpect(jsonPath("$.status").value("FILLED"));
    // Bob wants 0.25 for No and Carol wants 0.75 for Yes, which is one credit per pair.
    place(bob, "NO", "SELL", "0.25", 40).andExpect(jsonPath("$.status").value("OPEN"));
    place(carol, "YES", "SELL", "0.75", 40).andExpect(jsonPath("$.status").value("FILLED"));

    mvc.perform(get("/api/v1/practice/markets/" + market))
        .andExpect(jsonPath("$.recentFills[*].kind", contains("BURN", "TRANSFER", "MINT")))
        .andExpect(jsonPath("$.market.openPairs").value(60));
    assertThat(column(alice, "balance")).isEqualByComparingTo("9968"); // -60 + 28
    assertThat(column(bob, "balance")).isEqualByComparingTo("9970"); // -40 + 10
    assertThat(column(carol, "balance")).isEqualByComparingTo("10002"); // -28 + 30
  }

  @Test
  void bestPriceThenOldestOrderFillsFirstAndTheRestStaysInTheBook() throws Exception {
    TestUser carol = TestUser.signUp(mvc);
    long older = idOf(place(alice, "NO", "BUY", "0.45", 10)); // Yes at 0.55
    long younger = idOf(place(bob, "NO", "BUY", "0.45", 10)); // Yes at 0.55
    long better = idOf(place(bob, "NO", "BUY", "0.50", 10)); // Yes at 0.50
    place(carol, "YES", "BUY", "0.55", 15)
        .andExpect(jsonPath("$.status").value("FILLED"))
        .andExpect(jsonPath("$.filled").value(15));
    alice
        .get("/api/v1/practice/orders")
        .andExpect(jsonPath("$.items[0].id").value(older))
        .andExpect(jsonPath("$.items[0].filled").value(5));
    bob.get("/api/v1/practice/orders")
        .andExpect(jsonPath("$.items[0].id").value(better))
        .andExpect(jsonPath("$.items[0].status").value("FILLED"))
        .andExpect(jsonPath("$.items[1].id").value(younger))
        .andExpect(jsonPath("$.items[1].filled").value(0));
    mvc.perform(get("/api/v1/practice/markets/" + market))
        .andExpect(jsonPath("$.asks[0].price").value(0.55))
        .andExpect(jsonPath("$.asks[0].size").value(15));
  }

  @Test
  void reservedCreditsAndSharesCannotBeUsedTwice() throws Exception {
    place(alice, "YES", "BUY", "0.60", 10_000).andExpect(status().isCreated());
    place(alice, "YES", "BUY", "0.60", 10_000)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("INSUFFICIENT_CREDITS"));
    place(bob, "NO", "BUY", "0.40", 100).andExpect(status().isCreated());
    place(alice, "YES", "SELL", "0.90", 80).andExpect(status().isCreated());
    place(alice, "YES", "SELL", "0.90", 30)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("INSUFFICIENT_SHARES"));
  }

  @Test
  void cancellingGivesTheReservationBack() throws Exception {
    long id = idOf(place(alice, "YES", "BUY", "0.60", 100));
    place(bob, "NO", "BUY", "0.40", 30);
    bob.delete("/api/v1/practice/orders/" + id).andExpect(status().isNotFound());
    alice
        .delete("/api/v1/practice/orders/" + id)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"))
        .andExpect(jsonPath("$.filled").value(30));
    alice.delete("/api/v1/practice/orders/" + id).andExpect(status().isOk());
    assertThat(column(alice, "reserved")).isZero();
    assertThat(column(alice, "balance")).isEqualByComparingTo("9982");
    long filled = idOf(place(bob, "YES", "BUY", "0.50", 5));
    place(alice, "NO", "BUY", "0.50", 5);
    bob.delete("/api/v1/practice/orders/" + filled)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ORDER_FILLED"));
  }

  @Test
  void aUserNeverTradesWithThemselves() throws Exception {
    place(alice, "YES", "BUY", "0.60", 10);
    place(alice, "NO", "BUY", "0.40", 10)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("CANCELLED"))
        .andExpect(jsonPath("$.cancelReason").value("SELF_TRADE"))
        .andExpect(jsonPath("$.filled").value(0));
    assertThat(column(alice, "reserved")).isEqualByComparingTo("6");
  }

  @Test
  void aRepeatedKeyPlacesOneOrder() throws Exception {
    String key = UUID.randomUUID().toString();
    String json = order("YES", "BUY", "0.60", 10);
    List<Integer> statuses = new ArrayList<>();
    try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
      List<Future<Integer>> calls = new ArrayList<>();
      for (int i = 0; i < 8; i++) {
        calls.add(pool.submit(() -> send(alice, key, json).andReturn().getResponse().getStatus()));
      }
      for (Future<Integer> call : calls) {
        statuses.add(call.get());
      }
    }
    assertThat(statuses).containsOnlyOnce(201).filteredOn(s -> s == 200).hasSize(7);
    assertThat(column(alice, "reserved")).isEqualByComparingTo("6");
    send(alice, key, order("YES", "BUY", "0.61", 10)).andExpect(status().isUnprocessableContent());
  }

  @Test
  void settlesFromTheRealResultOnce() throws Exception {
    place(alice, "YES", "BUY", "0.60", 100);
    place(bob, "NO", "BUY", "0.40", 100);
    place(alice, "YES", "SELL", "0.90", 50);
    place(bob, "YES", "BUY", "0.10", 100);
    exchange.resolve(realMarket, "0.25");
    exchange.refresh(realMarket);
    place(alice, "YES", "BUY", "0.60", 1).andExpect(jsonPath("$.code").value("MARKET_CLOSED"));
    practice.settleResolved();
    practice.settleResolved();
    assertThat(column(alice, "balance")).isEqualByComparingTo("9965"); // -60 + 25
    assertThat(column(bob, "balance")).isEqualByComparingTo("10035"); // -40 + 75
    assertThat(column(bob, "reserved")).isZero();
    alice.get("/api/v1/practice/orders?status=OPEN").andExpect(jsonPath("$.items", hasSize(0)));
    mvc.perform(get("/api/v1/practice/markets/" + market))
        .andExpect(jsonPath("$.market.status").value("SETTLED"))
        .andExpect(jsonPath("$.bids", hasSize(0)));
  }

  @Test
  void copiesRealMarketsOncePerEventAndNeverTwice() {
    String event = "Event " + UUID.randomUUID();
    for (int i = 0; i < 2; i++) {
      jdbc.sql("UPDATE markets SET event_title = ? WHERE id = ?")
          .param(event)
          .param(exchange.listMarket("0.40", "500", "0.42", "500"))
          .update();
    }
    practice.copyRealMarkets();
    practice.copyRealMarkets();
    assertThat(
            jdbc.sql(
                    """
                    SELECT count(*) FROM practice_markets p JOIN markets m ON m.id = p.market_id
                    WHERE m.event_title = ?
                    """)
                .param(event)
                .query(Long.class)
                .single())
        .isEqualTo(1);
  }

  @Test
  void randomOrdersFromManyUsersAtOnceKeepTheBooksBalanced() throws Exception {
    List<TestUser> users = new ArrayList<>();
    for (int i = 0; i < 8; i++) {
      users.add(TestUser.signUp(mvc));
    }
    List<Future<?>> work = new ArrayList<>();
    try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
      for (int u = 0; u < users.size(); u++) {
        TestUser user = users.get(u);
        Random random = new Random(42 + u);
        work.add(
            pool.submit(() -> {
              for (int i = 0; i < 40; i++) {
                String price = "0." + (30 + random.nextInt(40));
                ResultActions result =
                    place(
                        user,
                        random.nextBoolean() ? "YES" : "NO",
                        random.nextInt(3) == 0 ? "SELL" : "BUY",
                        price,
                        1 + random.nextInt(50));
                int status = result.andReturn().getResponse().getStatus();
                assertThat(status).isIn(201, 409);
                if (status == 201 && random.nextInt(4) == 0) {
                  user.delete("/api/v1/practice/orders/" + idOf(result));
                }
              }
              return null;
            }));
      }
    }
    for (Future<?> f : work) {
      f.get();
    }
    long crossed =
        jdbc.sql(
                """
                SELECT count(*) FROM practice_orders b JOIN practice_orders a
                  ON a.practice_market_id = b.practice_market_id AND a.yes_price <= b.yes_price
                WHERE b.practice_market_id = ? AND b.status = 'OPEN' AND a.status = 'OPEN'
                  AND b.book_side = 'BID' AND a.book_side = 'ASK'
                """)
            .param(market)
            .query(Long.class)
            .single();
    assertThat(crossed).as("orders that should have matched").isZero();
    exchange.resolve(realMarket, "1");
    exchange.refresh(realMarket);
    practice.settleResolved();
  }

  @Test
  void validatesInputAndKeepsOrdersPrivate() throws Exception {
    place(alice, "YES", "BUY", "0.60", 0).andExpect(jsonPath("$.errors.quantity").exists());
    place(alice, "YES", "BUY", "0.605", 1).andExpect(jsonPath("$.errors.price").exists());
    place(alice, "YES", "BUY", "1.00", 1).andExpect(jsonPath("$.errors.price").exists());
    place(alice, "YES", "BUY", "0.60", 1).andExpect(status().isCreated());
    bob.get("/api/v1/practice/orders").andExpect(jsonPath("$.items", hasSize(0)));
    mvc.perform(get("/api/v1/practice/orders")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/practice/markets")).andExpect(status().isOk());
  }

  private long botOrders() {
    return jdbc.sql(
            """
            SELECT count(*) FROM practice_orders o JOIN users u ON u.id = o.user_id
            WHERE u.kind = 'BOT' AND o.practice_market_id = ? AND o.status = 'OPEN'
            """)
        .param(market)
        .query(Long.class)
        .single();
  }

  @Test
  void botsQuoteAroundTheRealPriceAndSaySo() throws Exception {
    bots.quoteAll();
    alice
        .get("/api/v1/practice/markets/" + market)
        .andExpect(jsonPath("$.bids[*].price", contains(0.4, 0.39, 0.38)))
        .andExpect(jsonPath("$.asks[*].price", contains(0.42, 0.43, 0.44)))
        .andExpect(jsonPath("$.asks[*].size", contains(50, 100, 150)))
        .andExpect(jsonPath("$.asks[*].bots", contains(true, true, true)));
    place(alice, "YES", "SELL", "0.42", 1).andExpect(status().isConflict());
    place(alice, "NO", "BUY", "0.58", 5).andExpect(status().isCreated());
    // A person at the same price makes the level a mixed one.
    alice
        .get("/api/v1/practice/markets/" + market)
        .andExpect(jsonPath("$.asks[0].size").value(55))
        .andExpect(jsonPath("$.asks[0].bots").value(false));
  }

  @Test
  void botsLeaveGoodOrdersAloneAndFollowThePrice() throws Exception {
    bots.quoteAll();
    String ids =
        "SELECT string_agg(id::text, ',' ORDER BY id) FROM practice_orders WHERE status = 'OPEN' AND practice_market_id = ?";
    String before = jdbc.sql(ids).param(market).query(String.class).single();
    bots.quoteAll();
    assertThat(jdbc.sql(ids).param(market).query(String.class).single()).isEqualTo(before);

    exchange.setBook(realMarket, "0.60", "500", "0.64", "500");
    bots.quoteAll();
    alice
        .get("/api/v1/practice/markets/" + market)
        .andExpect(jsonPath("$.bids[*].price", contains(0.6, 0.59, 0.58)))
        .andExpect(jsonPath("$.asks[*].price", contains(0.64, 0.65, 0.66)));

    exchange.close(realMarket);
    exchange.refresh(realMarket);
    bots.quoteAll();
    assertThat(botOrders()).isZero();
  }

  @Test
  void aBotStopsBuyingWhenItHoldsTooMuchAndSellsWhatItHas() throws Exception {
    for (int i = 0; i < 4; i++) {
      bots.quoteAll();
      // Alice sells Yes, in the form of buying No, to every bid of the bot.
      place(alice, "NO", "BUY", "0.70", 300).andExpect(status().isCreated());
      jdbc.sql("UPDATE markets SET quoted_at = now() WHERE id = ?").param(realMarket).update();
    }
    long held =
        jdbc.sql(
                """
                SELECT sum(CASE outcome WHEN 'YES' THEN quantity ELSE -quantity END)
                FROM practice_positions p JOIN users u ON u.id = p.user_id
                WHERE u.kind = 'BOT' AND p.practice_market_id = ?
                """)
            .param(market)
            .query(Long.class)
            .single();
    assertThat(held).isBetween(500L, 800L);
    // Bob takes what Alice still offers (600) and the first asks of the bot (300). After that it
    // offers shares it already has instead of buying No.
    place(bob, "YES", "BUY", "0.44", 900).andExpect(status().isCreated());
    bots.quoteAll();
    assertThat(
            jdbc.sql(
                    """
                    SELECT count(*) FROM practice_orders o JOIN users u ON u.id = o.user_id
                    WHERE u.kind = 'BOT' AND practice_market_id = ? AND side = 'SELL' AND outcome = 'YES'
                    """)
                .param(market)
                .query(Long.class)
                .single())
        .isPositive();
  }

  @Test
  void oldQuotesWithoutFillsAreForgotten() throws Exception {
    bots.quoteAll();
    exchange.close(realMarket);
    exchange.refresh(realMarket);
    bots.quoteAll();
    jdbc.sql(
            "UPDATE practice_orders SET created_at = now() - interval '2 days' WHERE practice_market_id = ?")
        .param(market)
        .update();
    long id = idOf(orderOfAPerson());
    assertThat(bots.forgetOldQuotes()).isGreaterThanOrEqualTo(6);
    assertThat(
            jdbc.sql("SELECT count(*) FROM practice_orders WHERE id = ?")
                .param(id)
                .query(Long.class)
                .single())
        .isEqualTo(1);
  }

  private ResultActions orderOfAPerson() throws Exception {
    long real = exchange.listMarket("0.40", "500", "0.42", "500");
    market =
        jdbc.sql("INSERT INTO practice_markets (market_id) VALUES (?) RETURNING id")
            .param(real)
            .query(Long.class)
            .single();
    ResultActions placed = place(alice, "YES", "BUY", "0.10", 5);
    alice.delete("/api/v1/practice/orders/" + idOf(placed)).andExpect(status().isOk());
    jdbc.sql("UPDATE practice_orders SET created_at = now() - interval '2 days' WHERE id = ?")
        .param(idOf(placed))
        .update();
    return placed;
  }
}
