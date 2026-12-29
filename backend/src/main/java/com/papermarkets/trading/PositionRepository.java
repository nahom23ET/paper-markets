package com.papermarkets.trading;

import com.papermarkets.market.Outcome;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PositionRepository extends JpaRepository<Position, Long> {

  Optional<Position> findByUserIdAndMarketIdAndOutcome(long userId, long marketId, Outcome outcome);

  @Query(
      "select p from Position p where p.marketId = :marketId and p.quantity > 0 order by p.userId, p.id")
  List<Position> findOpen(long marketId);

  @Query(
      """
      select distinct p.marketId from Position p join Market m on m.id = p.marketId
      where p.quantity > 0 and m.status = com.papermarkets.market.MarketStatus.RESOLVED
      order by p.marketId
      """)
  List<Long> findMarketsToSettle();
}
