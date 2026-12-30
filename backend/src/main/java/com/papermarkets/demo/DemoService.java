package com.papermarkets.demo;

import com.papermarkets.account.Account;
import com.papermarkets.account.AccountKind;
import com.papermarkets.account.LedgerService;
import com.papermarkets.account.LedgerType;
import com.papermarkets.common.ApiException;
import com.papermarkets.demo.DemoScript.Action;
import com.papermarkets.demo.DemoScript.Candidate;
import com.papermarkets.demo.DemoScript.Step;
import com.papermarkets.market.HistoryRange;
import com.papermarkets.market.MarketQueryService;
import com.papermarkets.market.MarketSource;
import com.papermarkets.market.MarketSyncService;
import com.papermarkets.market.PricePoint;
import com.papermarkets.trading.Position;
import com.papermarkets.trading.PositionRepository;
import com.papermarkets.user.CurrentUser;
import com.papermarkets.user.UserKind;
import com.papermarkets.user.UserService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Gives a visitor an account of their own that already has a month of example trades. */
@Service
@ConditionalOnBooleanProperty("app.demo.enabled")
public class DemoService {

  private static final Logger log = LoggerFactory.getLogger(DemoService.class);
  private static final Duration LOOK_BACK = Duration.ofDays(26);

  private record Finished(long id, BigDecimal yesPayout, OffsetDateTime resolvedAt) {}

  private final JdbcClient jdbc;
  private final JdbcTemplate batch;
  private final MarketSyncService sync;
  private final MarketQueryService markets;
  private final UserService users;
  private final LedgerService ledger;
  private final PositionRepository positions;
  private final TransactionTemplate transactions;
  private final Clock clock;
  private volatile DemoScript script;

  DemoService(
      JdbcClient jdbc,
      JdbcTemplate batch,
      MarketSyncService sync,
      MarketQueryService markets,
      UserService users,
      LedgerService ledger,
      PositionRepository positions,
      TransactionTemplate transactions,
      Clock clock) {
    this.jdbc = jdbc;
    this.batch = batch;
    this.sync = sync;
    this.markets = markets;
    this.users = users;
    this.ledger = ledger;
    this.positions = positions;
    this.transactions = transactions;
    this.clock = clock;
  }

  /** Writes a new script from real past prices. This asks the exchanges, so it runs ahead. */
  public synchronized void prepare() {
    Instant now = clock.instant();
    try {
      sync.importFinished(MarketSource.POLYMARKET, now.minus(LOOK_BACK));
    } catch (RuntimeException e) {
      log.warn("No finished markets for the demo from the exchange, using known ones: {}", e + "");
    }
    DemoScript written = DemoScript.write(finished(now), open(now), now);
    if (written.steps().isEmpty()) {
      log.warn("There are no markets to fill a demo account with yet");
      return;
    }
    script = written;
    log.info("Demo script ready with {} steps", written.steps().size());
  }

  /** The busiest markets of every category first, one per event. */
  private List<Candidate> finished(Instant now) {
    return jdbc
        .sql(
            """
            SELECT id, yes_payout, resolved_at FROM (
                SELECT DISTINCT ON (COALESCE(event_title, title)) * FROM markets
                WHERE status = 'RESOLVED' AND yes_payout IN (0, 1)
                  AND resolved_at BETWEEN :from AND :now
                  AND opened_at < resolved_at - interval '2 days'
                ORDER BY COALESCE(event_title, title), volume_total DESC
            ) m
            ORDER BY row_number() OVER (PARTITION BY category ORDER BY volume_total DESC),
                     volume_total DESC
            LIMIT 30
            """)
        .param("from", now.minus(LOOK_BACK).atOffset(ZoneOffset.UTC))
        .param("now", now.atOffset(ZoneOffset.UTC))
        .query(Finished.class)
        .list()
        .stream()
        .map(m -> new Candidate(m.id(), m.yesPayout(), m.resolvedAt().toInstant(), history(m.id())))
        .toList();
  }

  private List<Candidate> open(Instant now) {
    return jdbc
        .sql(
            """
            SELECT id FROM (
                SELECT DISTINCT ON (COALESCE(event_title, title)) * FROM markets
                WHERE status = 'OPEN' AND yes_bid >= 0.15 AND yes_ask <= 0.85
                  AND opened_at < CAST(:now AS timestamptz) - interval '3 days'
                  AND closes_at > CAST(:now AS timestamptz) + interval '7 days'
                ORDER BY COALESCE(event_title, title), volume_total DESC
            ) m
            ORDER BY row_number() OVER (PARTITION BY category ORDER BY volume_total DESC),
                     volume_total DESC
            LIMIT 8
            """)
        .param("now", now.atOffset(ZoneOffset.UTC))
        .query(Long.class)
        .list()
        .stream()
        .map(id -> new Candidate(id, null, null, history(id)))
        .toList();
  }

  private List<PricePoint> history(long marketId) {
    try {
      return markets.history(marketId, HistoryRange.MONTH);
    } catch (RuntimeException e) {
      // The script simply skips markets without prices.
      return List.of();
    }
  }

  /** Visitors who arrive together right after a start wait for the same script. */
  private synchronized void prepareOnce() {
    if (script == null) {
      prepare();
    }
  }

  public CurrentUser create() {
    if (script == null) {
      prepareOnce();
    }
    DemoScript current = script;
    if (current == null) {
      throw ApiException.unavailable(
          "DEMO_NOT_READY", "The demo is still being prepared. Try again in a minute.");
    }
    return transactions.execute(status -> play(current));
  }

  /** Everything goes through the ledger, so a demo account adds up like any other. */
  private CurrentUser play(DemoScript current) {
    String name = "demo-" + UUID.randomUUID().toString().substring(0, 8);
    CurrentUser user = users.createWithoutPassword(UserKind.DEMO, name, current.startedAt());
    Account account = ledger.lock(user.id(), AccountKind.MAIN);
    Map<String, Position> held = new LinkedHashMap<>();
    int number = 0;
    for (Step step : current.steps()) {
      Position position =
          held.computeIfAbsent(
              step.marketId() + ":" + step.outcome(),
              key -> new Position(user.id(), step.marketId(), step.outcome()));
      BigDecimal cost = position.getCost();
      BigDecimal credits = step.credits();
      BigDecimal profit = null;
      if (step.action() == Action.BUY) {
        position.add(step.quantity(), credits.negate());
      } else {
        profit = position.remove(step.quantity(), credits);
      }
      if (step.action() == Action.PAYOUT) {
        insertPayout(user.id(), step, cost, credits, profit);
        ledger.post(
            account,
            LedgerType.SETTLEMENT,
            credits,
            "market:" + step.marketId() + ":" + step.outcome(),
            step.at());
      } else {
        long trade = insertTrade(user.id(), step, credits.abs(), profit, "demo-" + ++number);
        ledger.post(
            account,
            step.action() == Action.BUY ? LedgerType.BUY : LedgerType.SELL,
            credits,
            "trade:" + trade,
            step.at());
      }
    }
    positions.saveAll(new ArrayList<>(held.values()));
    batch.batchUpdate(
        "INSERT INTO account_snapshots (user_id, taken_at, value) VALUES (?, ?, ?)",
        current.values(),
        200,
        (statement, value) -> {
          statement.setLong(1, user.id());
          statement.setObject(2, value.at().atOffset(ZoneOffset.UTC));
          statement.setBigDecimal(3, value.value());
        });
    return user;
  }

  private long insertTrade(
      long userId, Step step, BigDecimal amount, BigDecimal profit, String key) {
    return jdbc.sql(
            """
            INSERT INTO trades (user_id, market_id, outcome, side, requested_quantity, limit_price,
                quantity, price, amount, realized_pnl, idempotency_key, created_at)
            VALUES (:userId, :marketId, :outcome, :side, :quantity, :price, :quantity, :price, :amount,
                CAST(:profit AS numeric), :key, :at)
            RETURNING id
            """)
        .params(parameters(userId, step))
        .param("side", step.action().name())
        .param("amount", amount)
        .param("profit", profit)
        .param("key", key)
        .query(Long.class)
        .single();
  }

  private void insertPayout(
      long userId, Step step, BigDecimal cost, BigDecimal amount, BigDecimal profit) {
    jdbc.sql(
            """
            INSERT INTO payouts (user_id, market_id, outcome, quantity, cost, payout_price, amount,
                realized_pnl, created_at)
            VALUES (:userId, :marketId, :outcome, :quantity, :cost, :price, :amount, :profit, :at)
            """)
        .params(parameters(userId, step))
        .param("cost", cost)
        .param("amount", amount)
        .param("profit", profit)
        .update();
  }

  private static Map<String, Object> parameters(long userId, Step step) {
    return Map.of(
        "userId", userId,
        "marketId", step.marketId(),
        "outcome", step.outcome().name(),
        "quantity", step.quantity(),
        "price", step.price(),
        "at", step.at().atOffset(ZoneOffset.UTC));
  }
}
