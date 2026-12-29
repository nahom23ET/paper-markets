package com.papermarkets.market;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface MarketRepository
    extends JpaRepository<Market, Long>, JpaSpecificationExecutor<Market> {

  /** Unresolved markets that discovery has not refreshed lately, busiest first. */
  @Query(
      """
      select m from Market m
      where m.source = :source and m.status <> com.papermarkets.market.MarketStatus.RESOLVED
        and m.syncedAt < :before
      order by m.syncedAt
      """)
  List<Market> findStale(MarketSource source, Instant before, Limit limit);

  /** Unresolved markets in which somebody still holds shares. */
  @Query(
      value =
          """
          SELECT * FROM markets m WHERE m.status <> 'RESOLVED'
            AND EXISTS (SELECT 1 FROM positions p WHERE p.market_id = m.id AND p.quantity > 0)
          """,
      nativeQuery = true)
  List<Market> findHeld();
}
