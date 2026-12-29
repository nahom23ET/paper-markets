package com.papermarkets.practice;

import com.papermarkets.common.ApiException;
import com.papermarkets.market.Outcome;
import com.papermarkets.market.Side;
import com.papermarkets.practice.BotQuotes.Quote;
import com.papermarkets.practice.PracticeOrder.Status;
import com.papermarkets.practice.dto.PlaceOrderRequest;
import com.papermarkets.user.UserKind;
import com.papermarkets.user.UserService;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Keeps orders near the real price, so there is always somebody to trade with. Bots have no special
 * rights: they start with the same credits as everybody and use the same order service.
 */
@Service
public class PracticeBots {

  /** Several, because one user may only have 100 open orders. Each market belongs to one bot. */
  static final int BOTS = 5;

  /** A bot stops buying more of an outcome when it holds this many shares more of it. */
  static final BigDecimal MAX_EXPOSURE = BigDecimal.valueOf(500);

  private static final Logger log = LoggerFactory.getLogger(PracticeBots.class);

  private record Target(long id, boolean open, BigDecimal yesBid, BigDecimal yesAsk) {}

  private final JdbcClient jdbc;
  private final UserService users;
  private final PracticeOrderRepository orders;
  private final PracticePositionRepository positions;
  private final PracticeOrderService exchange;
  private final TransactionTemplate transactions;
  private final Clock clock;

  PracticeBots(
      JdbcClient jdbc,
      UserService users,
      PracticeOrderRepository orders,
      PracticePositionRepository positions,
      PracticeOrderService exchange,
      TransactionTemplate transactions,
      Clock clock) {
    this.jdbc = jdbc;
    this.users = users;
    this.orders = orders;
    this.positions = positions;
    this.exchange = exchange;
    this.transactions = transactions;
    this.clock = clock;
  }

  /** Moves the orders of all bots to the current real prices. */
  public void quoteAll() {
    List<Long> bots = bots();
    List<Target> targets =
        jdbc.sql(
                """
                SELECT p.id, m.status = 'OPEN' AS open, m.yes_bid, m.yes_ask
                FROM practice_markets p JOIN markets m ON m.id = p.market_id
                WHERE p.status = 'OPEN' ORDER BY p.id
                """)
            .query(Target.class)
            .list();
    for (Target target : targets) {
      try {
        quote(bots.get((int) (target.id() % BOTS)), target);
      } catch (ApiException e) {
        // Out of credits, or the market closed a moment ago. The next run looks again.
        log.debug("Bot skipped practice market {}: {}", target.id(), e.getMessage());
      } catch (RuntimeException e) {
        log.error("Quoting practice market {} failed", target.id(), e);
      }
    }
  }

  private void quote(long bot, Target target) {
    Map<Quote, Long> wanted =
        target.open() ? BotQuotes.around(target.yesBid(), target.yesAsk()) : Map.of();
    for (PracticeOrder order :
        orders.findByUserIdAndPracticeMarketIdAndStatus(bot, target.id(), Status.OPEN)) {
      Long size = wanted.get(new Quote(order.getBookSide(), order.getYesPrice()));
      if (size != null && order.getRemaining() * 2 >= size) {
        wanted.remove(new Quote(order.getBookSide(), order.getYesPrice()));
      } else {
        exchange.cancel(bot, order.getId());
      }
    }
    if (wanted.isEmpty()) {
      return;
    }
    Shares yes = shares(bot, target.id(), Outcome.YES);
    Shares no = shares(bot, target.id(), Outcome.NO);
    BigDecimal exposure = yes.held.subtract(no.held);
    for (Map.Entry<Quote, Long> entry : wanted.entrySet()) {
      Quote quote = entry.getKey();
      boolean bid = quote.side() == BookSide.BID;
      if ((bid ? exposure : exposure.negate()).compareTo(MAX_EXPOSURE) >= 0) {
        continue;
      }
      // Selling shares it already has frees credits. Buying the other outcome would lock up more.
      Shares sellable = bid ? no : yes;
      long size = entry.getValue();
      boolean sell = sellable.take(size);
      Outcome outcome = bid == sell ? Outcome.NO : Outcome.YES;
      exchange.place(
          bot,
          UUID.randomUUID().toString(),
          new PlaceOrderRequest(
              target.id(),
              outcome,
              sell ? Side.SELL : Side.BUY,
              BookSide.yesPrice(outcome, quote.yesPrice()),
              size));
    }
  }

  private static final class Shares {
    private final BigDecimal held;
    private BigDecimal free;

    private Shares(BigDecimal held, BigDecimal free) {
      this.held = held;
      this.free = free;
    }

    private boolean take(long size) {
      BigDecimal shares = BigDecimal.valueOf(size);
      if (free.compareTo(shares) < 0) {
        return false;
      }
      free = free.subtract(shares);
      return true;
    }
  }

  private Shares shares(long bot, long practiceMarketId, Outcome outcome) {
    return positions
        .findByUserIdAndPracticeMarketIdAndOutcome(bot, practiceMarketId, outcome)
        .map(p -> new Shares(p.getQuantity(), p.getQuantity().subtract(p.getReserved())))
        .orElseGet(() -> new Shares(BigDecimal.ZERO, BigDecimal.ZERO));
  }

  /** Always in the same order, so a market keeps its bot. */
  private List<Long> bots() {
    record Bot(long id, String username) {}
    Map<String, Long> known =
        jdbc
            .sql("SELECT id, username FROM users WHERE kind = 'BOT'")
            .query(Bot.class)
            .list()
            .stream()
            .collect(Collectors.toMap(Bot::username, Bot::id));
    List<Long> ids = new ArrayList<>();
    for (int i = 1; i <= BOTS; i++) {
      String name = "bot-" + i;
      ids.add(
          known.containsKey(name)
              ? known.get(name)
              : transactions.execute(
                  status -> users.createWithoutPassword(UserKind.BOT, name, clock.instant()).id()));
    }
    return ids;
  }

  /** Moving a quote leaves a cancelled order behind. Those without any fill are of no use. */
  public int forgetOldQuotes() {
    return jdbc.sql(
            """
            DELETE FROM practice_orders o USING users u
            WHERE u.id = o.user_id AND u.kind = 'BOT' AND o.status = 'CANCELLED'
              AND o.remaining = o.quantity AND o.created_at < now() - interval '1 day'
            """)
        .update();
  }
}
