package com.papermarkets.portfolio;

import com.papermarkets.common.PageResponse;
import com.papermarkets.portfolio.dto.PositionResponse;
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
