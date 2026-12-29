package com.papermarkets.portfolio;

import com.papermarkets.common.PageResponse;
import com.papermarkets.portfolio.dto.PayoutResponse;
import com.papermarkets.portfolio.dto.PortfolioSummary;
import com.papermarkets.portfolio.dto.PositionResponse;
import com.papermarkets.portfolio.dto.TradeHistoryItem;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only views of one user's trading. Every query filters by that user's id. */
@Service
@Transactional(readOnly = true)
public class PortfolioService {

  private final JdbcClient jdbc;

  PortfolioService(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public PortfolioSummary summary(long userId) {
    return jdbc.sql(
            """
            SELECT a.balance AS cash, p.value AS positions_value, a.balance + p.value AS equity,
                   p.value - p.cost AS unrealized_pnl, p.realized AS realized_pnl
            FROM accounts a
            CROSS JOIN (
                SELECT COALESCE(sum(value), 0) AS value, COALESCE(sum(cost), 0) AS cost,
                       COALESCE(sum(realized_pnl), 0) AS realized
                FROM position_values WHERE user_id = :userId
            ) p
            WHERE a.user_id = :userId AND a.kind = 'MAIN'
            """)
        .param("userId", userId)
        .query(PortfolioSummary.class)
        .single();
  }

  public PageResponse<TradeHistoryItem> trades(long userId, int page, int size) {
    List<TradeHistoryItem> items =
        jdbc.sql(
                """
                SELECT t.id, t.market_id, m.title, t.outcome, t.side, t.quantity, t.price, t.amount,
                       CASE t.outcome WHEN 'YES' THEN m.yes_label ELSE m.no_label END AS outcome_label,
                       t.realized_pnl, t.created_at
                FROM trades t JOIN markets m ON m.id = t.market_id
                WHERE t.user_id = :userId ORDER BY t.id DESC LIMIT :size OFFSET :offset
                """)
            .param("userId", userId)
            .param("size", size)
            .param("offset", (long) page * size)
            .query(TradeHistoryItem.class)
            .list();
    long total =
        jdbc.sql("SELECT count(*) FROM trades WHERE user_id = ?")
            .param(userId)
            .query(Long.class)
            .single();
    return PageResponse.of(items, page, size, total);
  }

  public PageResponse<PayoutResponse> payouts(long userId, int page, int size) {
    List<PayoutResponse> items =
        jdbc.sql(
                """
                SELECT p.market_id, m.title, p.outcome, p.quantity, p.cost, p.payout_price, p.amount,
                       CASE p.outcome WHEN 'YES' THEN m.yes_label ELSE m.no_label END AS outcome_label,
                       p.realized_pnl, p.created_at
                FROM payouts p JOIN markets m ON m.id = p.market_id
                WHERE p.user_id = :userId ORDER BY p.id DESC LIMIT :size OFFSET :offset
                """)
            .param("userId", userId)
            .param("size", size)
            .param("offset", (long) page * size)
            .query(PayoutResponse.class)
            .list();
    long total =
        jdbc.sql("SELECT count(*) FROM payouts WHERE user_id = ?")
            .param(userId)
            .query(Long.class)
            .single();
    return PageResponse.of(items, page, size, total);
  }

  public PageResponse<PositionResponse> positions(long userId, Long marketId, int page, int size) {
    String from =
        """
         FROM position_values v JOIN markets m ON m.id = v.market_id
        WHERE v.user_id = :userId AND v.quantity > 0
          AND (CAST(:marketId AS BIGINT) IS NULL OR v.market_id = :marketId)
        """;
    List<PositionResponse> items =
        jdbc.sql(
                """
                SELECT v.market_id, m.title, m.status AS market_status, v.outcome, v.quantity,
                       CASE v.outcome WHEN 'YES' THEN m.yes_label ELSE m.no_label END AS outcome_label,
                       round(v.cost / v.quantity, 4) AS average_price, v.cost, v.mark_price, v.value,
                       v.value - v.cost AS unrealized_pnl
                """
                    + from
                    + " ORDER BY v.value DESC, v.id LIMIT :size OFFSET :offset")
            .param("userId", userId)
            .param("marketId", marketId)
            .param("size", size)
            .param("offset", (long) page * size)
            .query(PositionResponse.class)
            .list();
    long total =
        jdbc.sql("SELECT count(*)" + from)
            .param("userId", userId)
            .param("marketId", marketId)
            .query(Long.class)
            .single();
    return PageResponse.of(items, page, size, total);
  }
}
