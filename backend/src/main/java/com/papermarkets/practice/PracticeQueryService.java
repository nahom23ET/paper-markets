package com.papermarkets.practice;

import com.papermarkets.common.ApiException;
import com.papermarkets.common.PageResponse;
import com.papermarkets.practice.PracticeOrder.Status;
import com.papermarkets.practice.dto.OrderResponse;
import com.papermarkets.practice.dto.PracticeMarketDetail;
import com.papermarkets.practice.dto.PracticeMarketSummary;
import com.papermarkets.practice.dto.PracticePositionResponse;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class PracticeQueryService {

  private static final int BOOK_DEPTH = 12;
  private static final int RECENT_FILLS = 15;

  private static final String MARKETS =
      """
      SELECT p.id, p.market_id, m.title, m.category, m.yes_label, m.no_label, m.image_url, m.logo_url, m.other_logo_url,
             CASE WHEN p.status = 'SETTLED' THEN 'SETTLED' WHEN m.status = 'OPEN' THEN 'OPEN'
                  ELSE 'CLOSED' END AS status,
             m.closes_at, m.yes_payout, m.yes_bid AS real_yes_bid, m.yes_ask AS real_yes_ask,
             (SELECT max(yes_price) FROM practice_orders o WHERE o.practice_market_id = p.id
                AND o.status = 'OPEN' AND o.book_side = 'BID') AS best_bid,
             (SELECT min(yes_price) FROM practice_orders o WHERE o.practice_market_id = p.id
                AND o.status = 'OPEN' AND o.book_side = 'ASK') AS best_ask,
             (SELECT f.yes_price FROM practice_fills f WHERE f.practice_market_id = p.id
                ORDER BY f.id DESC LIMIT 1) AS last_price,
             p.open_pairs
      FROM practice_markets p JOIN markets m ON m.id = p.market_id
      """;

  private final JdbcClient jdbc;
  private final PracticeOrderRepository orders;

  PracticeQueryService(JdbcClient jdbc, PracticeOrderRepository orders) {
    this.jdbc = jdbc;
    this.orders = orders;
  }

  /** Open markets, the ones people trade in first. */
  public PageResponse<PracticeMarketSummary> markets(int page, int size) {
    String open = " WHERE p.status = 'OPEN' AND m.status = 'OPEN'";
    List<PracticeMarketSummary> items =
        jdbc.sql(
                MARKETS
                    + open
                    + " ORDER BY p.open_pairs DESC, m.volume_24h DESC, p.id LIMIT :size OFFSET :offset")
            .param("size", size)
            .param("offset", (long) page * size)
            .query(PracticeMarketSummary.class)
            .list();
    long total =
        jdbc.sql(
                "SELECT count(*) FROM practice_markets p JOIN markets m ON m.id = p.market_id"
                    + open)
            .query(Long.class)
            .single();
    return PageResponse.of(items, page, size, total);
  }

  public PracticeMarketDetail detail(long id) {
    PracticeMarketSummary market =
        jdbc.sql(MARKETS + " WHERE p.id = :id")
            .param("id", id)
            .query(PracticeMarketSummary.class)
            .optional()
            .orElseThrow(() -> ApiException.notFound("This market"));
    List<PracticeMarketDetail.Fill> fills =
        jdbc.sql(
                """
                SELECT yes_price, quantity, kind, created_at FROM practice_fills
                WHERE practice_market_id = :id ORDER BY id DESC LIMIT :limit
                """)
            .param("id", id)
            .param("limit", RECENT_FILLS)
            .query(PracticeMarketDetail.Fill.class)
            .list();
    return new PracticeMarketDetail(
        market, levels(id, "BID", "DESC"), levels(id, "ASK", "ASC"), fills);
  }

  private List<PracticeMarketDetail.Level> levels(long id, String bookSide, String direction) {
    return jdbc.sql(
            """
            SELECT yes_price AS price, sum(remaining) AS size, bool_and(u.kind = 'BOT') AS bots
            FROM practice_orders o JOIN users u ON u.id = o.user_id
            WHERE practice_market_id = :id AND status = 'OPEN' AND book_side = :side
            GROUP BY yes_price ORDER BY yes_price %s LIMIT :limit
            """
                .formatted(direction))
        .param("id", id)
        .param("side", bookSide)
        .param("limit", BOOK_DEPTH)
        .query(PracticeMarketDetail.Level.class)
        .list();
  }

  public PageResponse<OrderResponse> orders(
      long userId, Long practiceMarketId, Status status, int page, int size) {
    return PageResponse.of(
        orders.search(userId, practiceMarketId, status, PageRequest.of(page, size)),
        OrderResponse::of);
  }

  public PageResponse<PracticePositionResponse> positions(
      long userId, Long practiceMarketId, int page, int size) {
    String from =
        """
         FROM practice_positions h
        JOIN practice_markets p ON p.id = h.practice_market_id JOIN markets m ON m.id = p.market_id
        WHERE h.user_id = :userId AND h.quantity > 0
          AND (CAST(:marketId AS BIGINT) IS NULL OR p.id = :marketId)
        """;
    List<PracticePositionResponse> items =
        jdbc.sql(
                """
                SELECT p.id AS practice_market_id, m.title, h.outcome, h.quantity, h.reserved, h.cost,
                       CASE h.outcome WHEN 'YES' THEN m.yes_label ELSE m.no_label END AS outcome_label,
                       round(h.cost / h.quantity, 4) AS average_price
                """
                    + from
                    + " ORDER BY h.id DESC LIMIT :size OFFSET :offset")
            .param("userId", userId)
            .param("marketId", practiceMarketId)
            .param("size", size)
            .param("offset", (long) page * size)
            .query(PracticePositionResponse.class)
            .list();
    long total =
        jdbc.sql("SELECT count(*)" + from)
            .param("userId", userId)
            .param("marketId", practiceMarketId)
            .query(Long.class)
            .single();
    return PageResponse.of(items, page, size, total);
  }
}
