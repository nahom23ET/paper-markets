package com.papermarkets.market;

import com.papermarkets.market.dto.SportCount;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface MarketRepository
    extends JpaRepository<Market, Long>, JpaSpecificationExecutor<Market> {

  @Query(
      """
      select new com.papermarkets.market.dto.SportCount(m.sport, count(m)) from Market m
      where m.status = com.papermarkets.market.MarketStatus.OPEN and m.sport is not null
      group by m.sport order by count(m) desc, m.sport
      """)
  List<SportCount> countOpenBySport();

  /**
   * Unresolved markets that discovery has not refreshed lately. A time in the future means the
   * clock was set back, so its age is unknown.
   */
  @Query(
      """
      select m from Market m
      where m.source = :source and m.status <> com.papermarkets.market.MarketStatus.RESOLVED
        and (m.syncedAt < :before or m.syncedAt > :future)
      order by m.syncedAt
      """)
  List<Market> findStale(MarketSource source, Instant before, Instant future, Limit limit);

  @Transactional
  @Modifying
  @Query(
      value =
          """
          DELETE FROM markets m WHERE m.source = :source AND m.status = 'RESOLVED' AND m.resolved_at < :before
            AND NOT EXISTS (SELECT 1 FROM trades t WHERE t.market_id = m.id)
            AND NOT EXISTS (SELECT 1 FROM positions p WHERE p.market_id = m.id)
            AND NOT EXISTS (SELECT 1 FROM payouts p WHERE p.market_id = m.id)
            AND NOT EXISTS (SELECT 1 FROM practice_markets p WHERE p.market_id = m.id)
          """,
      nativeQuery = true)
  int deleteUntouchedBefore(String source, Instant before);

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
