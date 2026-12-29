package com.papermarkets.practice;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Keeps a set of practice markets going and closes them with the real result. */
@Service
public class PracticeMarketService {

  static final int TARGET = 40;

  private static final Logger log = LoggerFactory.getLogger(PracticeMarketService.class);

  private final JdbcClient jdbc;
  private final PracticeMarketRepository practiceMarkets;
  private final PracticeOrderService orders;

  PracticeMarketService(
      JdbcClient jdbc, PracticeMarketRepository practiceMarkets, PracticeOrderService orders) {
    this.jdbc = jdbc;
    this.practiceMarkets = practiceMarkets;
    this.orders = orders;
  }

  /** Copies the busiest undecided real markets, at most one per event, until there are enough. */
  @Transactional
  public int copyRealMarkets() {
    return jdbc.sql(
            """
            INSERT INTO practice_markets (market_id)
            SELECT id FROM (
                SELECT DISTINCT ON (event_title) id, volume_24h FROM markets m
                WHERE status = 'OPEN' AND yes_bid >= 0.05 AND yes_ask <= 0.95
                  AND closes_at > now() + interval '1 day'
                  AND NOT EXISTS (
                      SELECT 1 FROM practice_markets p JOIN markets c ON c.id = p.market_id
                      WHERE c.event_title = m.event_title)
                ORDER BY event_title, volume_24h DESC
            ) busiest
            ORDER BY volume_24h DESC
            LIMIT GREATEST(0, :target - (
                SELECT count(*) FROM practice_markets p JOIN markets c ON c.id = p.market_id
                WHERE p.status = 'OPEN' AND c.status = 'OPEN'))
            ON CONFLICT DO NOTHING
            """)
        .param("target", TARGET)
        .update();
  }

  /** Refreshing the real results is the job of the settlement and sync jobs. */
  public void settleResolved() {
    for (long id : practiceMarkets.findToSettle()) {
      try {
        orders.settle(id);
        log.info("Settled practice market {}", id);
      } catch (RuntimeException e) {
        log.error("Settling practice market {} failed", id, e);
      }
    }
  }
}
