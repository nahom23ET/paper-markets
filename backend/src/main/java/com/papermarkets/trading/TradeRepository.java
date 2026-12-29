package com.papermarkets.trading;

import com.papermarkets.market.Outcome;
import com.papermarkets.market.Side;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface TradeRepository extends JpaRepository<Trade, Long> {

  Optional<Trade> findByUserIdAndIdempotencyKey(long userId, String idempotencyKey);

  /**
   * How much this user took from one price level since a moment. Buying Yes at p and selling No at
   * 1 - p use up the same level, so both are counted.
   */
  @Query(
      """
      select coalesce(sum(t.quantity), 0) from Trade t
      where t.userId = :userId and t.marketId = :marketId and t.createdAt > :since
        and ((t.outcome = :outcome and t.side = :side and t.price = :price)
          or (t.outcome <> :outcome and t.side <> :side and t.price = :mirrorPrice))
      """)
  BigDecimal takenFromLevel(
      long userId,
      long marketId,
      Outcome outcome,
      Side side,
      BigDecimal price,
      BigDecimal mirrorPrice,
      Instant since);
}
