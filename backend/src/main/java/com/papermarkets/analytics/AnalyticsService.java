package com.papermarkets.analytics;

import com.papermarkets.analytics.AnalyticsResponse.CalibrationBin;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AnalyticsService {

  /**
   * One forecast per market and outcome: buying Yes at 0.70 says "70% likely". Several purchases
   * count once, at their average price, so splitting an order does not change the result.
   */
  private static final String FORECASTS =
      """
      WITH forecasts AS (
          SELECT LEAST(sum(t.amount) / sum(t.quantity), 1) AS entry,
                 CASE t.outcome WHEN 'YES' THEN m.yes_payout ELSE 1 - m.yes_payout END AS result
          FROM trades t JOIN markets m ON m.id = t.market_id
          WHERE t.user_id = :userId AND t.side = 'BUY' AND m.status = 'RESOLVED'
          GROUP BY t.market_id, t.outcome, m.yes_payout
      )
      """;

  private record Closed(long positions, long wins) {}

  private record Score(long forecasts, BigDecimal brier) {}

  private final JdbcClient jdbc;

  AnalyticsService(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public AnalyticsResponse analyse(long userId) {
    Closed closed =
        jdbc.sql(
                """
                SELECT count(*) AS positions, count(*) FILTER (WHERE realized_pnl > 0) AS wins
                FROM positions WHERE user_id = :userId AND quantity = 0
                """)
            .param("userId", userId)
            .query(Closed.class)
            .single();
    Score score =
        jdbc.sql(
                FORECASTS
                    + """
                    SELECT count(*) AS forecasts, round(avg((entry - result) ^ 2), 4) AS brier
                    FROM forecasts
                    """)
            .param("userId", userId)
            .query(Score.class)
            .single();
    List<CalibrationBin> bins =
        jdbc.sql(
                FORECASTS
                    + """
                    SELECT round(bin / 10, 1) AS "from", round((bin + 1) / 10, 1) AS "to", count(*) AS forecasts,
                           round(avg(entry), 4) AS average_entry_price,
                           round(avg(result), 4) AS average_result
                    FROM (SELECT entry, result, LEAST(floor(entry * 10), 9) AS bin FROM forecasts) b
                    GROUP BY bin ORDER BY bin
                    """)
            .param("userId", userId)
            .query(CalibrationBin.class)
            .list();
    BigDecimal winRate =
        closed.positions() == 0
            ? null
            : BigDecimal.valueOf(closed.wins())
                .divide(BigDecimal.valueOf(closed.positions()), 4, RoundingMode.HALF_UP);
    return new AnalyticsResponse(
        closed.positions(), closed.wins(), winRate, score.forecasts(), score.brier(), bins);
  }
}
