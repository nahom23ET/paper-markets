package com.papermarkets.market;

import com.papermarkets.market.adapter.SweepPositions;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcSweepPositions implements SweepPositions {

  private static final int MAX_LENGTH = 2000;

  private final JdbcClient jdbc;

  JdbcSweepPositions(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public String load(MarketSource source) {
    return jdbc.sql("SELECT cursor FROM sweep_positions WHERE source = ?")
        .param(source.name())
        .query(String.class)
        .optional()
        .orElse("");
  }

  @Override
  public void save(MarketSource source, String cursor) {
    jdbc.sql(
            """
            INSERT INTO sweep_positions (source, cursor) VALUES (:source, :cursor)
            ON CONFLICT (source) DO UPDATE SET cursor = EXCLUDED.cursor
            """)
        .param("source", source.name())
        .param("cursor", cursor.length() > MAX_LENGTH ? "" : cursor)
        .update();
  }
}
