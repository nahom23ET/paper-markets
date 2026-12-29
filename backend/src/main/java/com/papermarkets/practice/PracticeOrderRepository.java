package com.papermarkets.practice;

import com.papermarkets.practice.PracticeOrder.Status;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface PracticeOrderRepository extends JpaRepository<PracticeOrder, Long> {

  Optional<PracticeOrder> findByUserIdAndIdempotencyKey(long userId, String idempotencyKey);

  @Query("select o.practiceMarketId from PracticeOrder o where o.id = :id and o.userId = :userId")
  Optional<Long> findMarketOf(long id, long userId);

  List<PracticeOrder> findByPracticeMarketIdAndStatus(long practiceMarketId, Status status);

  List<PracticeOrder> findByUserIdAndPracticeMarketIdAndStatus(
      long userId, long practiceMarketId, Status status);

  long countByUserIdAndStatus(long userId, Status status);

  /**
   * Resting sell-Yes orders an incoming bid can reach, in priority order. It stops once there is
   * enough size, so a deep book is never loaded completely.
   */
  @Query(
      value =
          """
          SELECT * FROM practice_orders WHERE id IN (
              SELECT id FROM (
                  SELECT id, sum(remaining) OVER (ORDER BY yes_price, id) - remaining AS before
                  FROM practice_orders
                  WHERE practice_market_id = :marketId AND status = 'OPEN' AND book_side = 'ASK'
                    AND yes_price <= :limit
              ) q WHERE before < :quantity)
          ORDER BY yes_price, id
          """,
      nativeQuery = true)
  List<PracticeOrder> findAsksFor(long marketId, BigDecimal limit, long quantity);

  @Query(
      value =
          """
          SELECT * FROM practice_orders WHERE id IN (
              SELECT id FROM (
                  SELECT id, sum(remaining) OVER (ORDER BY yes_price DESC, id) - remaining AS before
                  FROM practice_orders
                  WHERE practice_market_id = :marketId AND status = 'OPEN' AND book_side = 'BID'
                    AND yes_price >= :limit
              ) q WHERE before < :quantity)
          ORDER BY yes_price DESC, id
          """,
      nativeQuery = true)
  List<PracticeOrder> findBidsFor(long marketId, BigDecimal limit, long quantity);

  @Query(
      """
      select o from PracticeOrder o where o.userId = :userId
        and (:marketId is null or o.practiceMarketId = :marketId)
        and (:status is null or o.status = :status)
      order by o.id desc
      """)
  Page<PracticeOrder> search(long userId, Long marketId, Status status, Pageable page);
}
