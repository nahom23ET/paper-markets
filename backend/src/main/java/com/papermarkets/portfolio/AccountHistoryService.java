package com.papermarkets.portfolio;

import com.papermarkets.account.LedgerService;
import com.papermarkets.portfolio.dto.AccountValue;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Remembers what accounts were worth, so a portfolio can draw a line. */
@Service
public class AccountHistoryService {

  private static final int MAX_POINTS = 300;

  private final JdbcClient jdbc;
  private final PortfolioService portfolio;

  AccountHistoryService(JdbcClient jdbc, PortfolioService portfolio) {
    this.jdbc = jdbc;
    this.portfolio = portfolio;
  }

  /** Values every account that has traded. A demo is dropped once its session is over. */
  @Transactional
  public int takeSnapshots() {
    return jdbc.sql(
            """
            INSERT INTO account_snapshots (user_id, taken_at, value)
            SELECT a.user_id, now(), a.balance + COALESCE((
                SELECT sum(v.value) FROM position_values v
                WHERE v.user_id = a.user_id AND v.quantity > 0), 0)
            FROM accounts a JOIN users u ON u.id = a.user_id
            WHERE a.kind = 'MAIN'
              AND (u.kind = 'PERSON' OR (u.kind = 'DEMO' AND u.created_at > now() - interval '7 days'))
              AND EXISTS (SELECT 1 FROM trades t WHERE t.user_id = a.user_id)
            ON CONFLICT DO NOTHING
            """)
        .update();
  }

  /** Keeps one value per hour after two days, and one per day after two months. */
  @Transactional
  public int thinOut() {
    int removed = 0;
    for (String[] rule : new String[][] {{"2 days", "hour"}, {"60 days", "day"}}) {
      removed +=
          jdbc.sql(
                  """
                  DELETE FROM account_snapshots s
                  WHERE s.taken_at < now() - CAST(:age AS interval)
                    AND EXISTS (
                        SELECT 1 FROM account_snapshots e
                        WHERE e.user_id = s.user_id AND e.taken_at < s.taken_at
                          AND e.taken_at >= date_trunc(:unit, s.taken_at, 'UTC'))
                  """)
              .param("age", rule[0])
              .param("unit", rule[1])
              .update();
    }
    return removed
        + jdbc.sql(
                """
                DELETE FROM account_snapshots s USING users u
                WHERE u.id = s.user_id AND u.kind = 'DEMO' AND u.created_at < now() - interval '8 days'
                """)
            .update();
  }

  /** Oldest first: the starting credits, what was remembered, and the value right now. */
  @Transactional(readOnly = true)
  public List<AccountValue> of(long userId) {
    List<AccountValue> remembered =
        jdbc.sql(
                """
                SELECT taken_at AS at, value FROM (
                    SELECT taken_at, value, row_number() OVER (ORDER BY taken_at) AS n,
                           count(*) OVER () AS total
                    FROM account_snapshots WHERE user_id = :userId AND taken_at < now()
                ) s
                WHERE (n - 1) % ceil(total / CAST(:max AS numeric)) = 0
                ORDER BY taken_at
                """)
            .param("userId", userId)
            .param("max", MAX_POINTS)
            .query(AccountValue.class)
            .list();
    record Times(OffsetDateTime createdAt, OffsetDateTime now, boolean demo) {}
    Times times =
        jdbc.sql("SELECT created_at, now() AS now, kind = 'DEMO' AS demo FROM users WHERE id = ?")
            .param(userId)
            .query(Times.class)
            .single();
    List<AccountValue> points = new ArrayList<>();
    var start = times.createdAt().withOffsetSameInstant(ZoneOffset.UTC).toInstant();
    // The values of a demo already begin with its starting credits.
    if (!times.demo() || remembered.isEmpty()) {
      if (!remembered.isEmpty() && remembered.getFirst().at().isBefore(start)) {
        start = remembered.getFirst().at();
      }
      points.add(new AccountValue(start, LedgerService.STARTING_CREDITS));
    }
    points.addAll(remembered);
    points.add(new AccountValue(times.now().toInstant(), portfolio.summary(userId).equity()));
    return points;
  }
}
