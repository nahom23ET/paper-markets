package com.papermarkets.market;

import java.util.List;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.health.contributor.Status;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * DEGRADED when an exchange has not been synced for ten minutes. The site still works then, so this
 * never counts for readiness, and a restart would not help.
 */
@Component("exchangeSync")
class ExchangesHealthIndicator implements HealthIndicator {

  static final Status DEGRADED = new Status("DEGRADED");

  private final JdbcClient jdbc;

  ExchangesHealthIndicator(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Health health() {
    List<String> fresh =
        jdbc.sql(
                """
                SELECT source FROM markets GROUP BY source
                HAVING max(synced_at) > now() - interval '10 minutes'
                """)
            .query(String.class)
            .list();
    return fresh.size() == MarketSource.values().length
        ? Health.up().build()
        : Health.status(DEGRADED).build();
  }
}
