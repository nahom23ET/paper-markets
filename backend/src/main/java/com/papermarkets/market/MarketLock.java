package com.papermarkets.market;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Row locks on markets. Trades share the row, settlement takes it alone, so no trade can slip in
 * while a market is being paid out. Take this lock before any account lock.
 */
@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class MarketLock {

  private final JdbcClient jdbc;

  MarketLock(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public Optional<MarketStatus> shared(long marketId) {
    return lock(marketId, "SELECT status FROM markets WHERE id = ? FOR SHARE");
  }

  public Optional<MarketStatus> exclusive(long marketId) {
    return lock(marketId, "SELECT status FROM markets WHERE id = ? FOR UPDATE");
  }

  private Optional<MarketStatus> lock(long marketId, String sql) {
    return jdbc.sql(sql).param(marketId).query(String.class).optional().map(MarketStatus::valueOf);
  }
}
