package com.papermarkets.market;

import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Upserts exchange data in one batch. A resolved market is final and is never written again. */
@Repository
public class MarketWriter {

  private static final String UPSERT =
      """
      INSERT INTO markets (source, external_id, event_title, title, description, category,
          yes_label, no_label, image_url, source_url, yes_token, series_ticker, status,
          yes_bid, yes_ask, last_price, volume_24h, volume_total, opened_at, closes_at,
          yes_payout, resolved_at, synced_at)
      VALUES (:source, :externalId, :eventTitle, :title, :description,
          COALESCE(:category, 'OTHER'), :yesLabel, :noLabel, :imageUrl, :sourceUrl, :yesToken,
          :seriesTicker, :status, :yesBid, :yesAsk, :lastPrice, COALESCE(:volume24h, 0),
          COALESCE(:volumeTotal, 0), :openedAt, :closesAt, :yesPayout, :resolvedAt, now())
      ON CONFLICT (source, external_id) DO UPDATE SET
          event_title = COALESCE(EXCLUDED.event_title, markets.event_title),
          title = EXCLUDED.title,
          description = EXCLUDED.description,
          category = COALESCE(:category, markets.category),
          yes_label = EXCLUDED.yes_label,
          no_label = EXCLUDED.no_label,
          image_url = EXCLUDED.image_url,
          source_url = COALESCE(EXCLUDED.source_url, markets.source_url),
          yes_token = EXCLUDED.yes_token,
          series_ticker = COALESCE(EXCLUDED.series_ticker, markets.series_ticker),
          status = EXCLUDED.status,
          yes_bid = EXCLUDED.yes_bid,
          yes_ask = EXCLUDED.yes_ask,
          last_price = EXCLUDED.last_price,
          volume_24h = EXCLUDED.volume_24h,
          volume_total = EXCLUDED.volume_total,
          opened_at = EXCLUDED.opened_at,
          closes_at = EXCLUDED.closes_at,
          yes_payout = EXCLUDED.yes_payout,
          resolved_at = EXCLUDED.resolved_at,
          synced_at = EXCLUDED.synced_at
      WHERE markets.status <> 'RESOLVED'
      """;

  private final NamedParameterJdbcTemplate jdbc;

  MarketWriter(NamedParameterJdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional
  public void upsert(List<MarketSnapshot> snapshots) {
    // A fixed order means two overlapping batches cannot deadlock.
    MapSqlParameterSource[] rows =
        snapshots.stream()
            .sorted(Comparator.comparing(MarketSnapshot::externalId))
            .map(MarketWriter::parameters)
            .toArray(MapSqlParameterSource[]::new);
    if (rows.length > 0) {
      jdbc.batchUpdate(UPSERT, rows);
    }
  }

  private static MapSqlParameterSource parameters(MarketSnapshot m) {
    return new MapSqlParameterSource()
        .addValue("source", m.source().name())
        .addValue("externalId", m.externalId())
        .addValue("eventTitle", cut(m.eventTitle(), 500), Types.VARCHAR)
        .addValue("title", cut(m.title(), 700))
        .addValue("description", m.description(), Types.VARCHAR)
        .addValue("category", m.category() == null ? null : m.category().name(), Types.VARCHAR)
        .addValue("yesLabel", cut(m.yesLabel(), 200))
        .addValue("noLabel", cut(m.noLabel(), 200))
        .addValue("imageUrl", https(m.imageUrl()), Types.VARCHAR)
        .addValue("sourceUrl", https(m.sourceUrl()), Types.VARCHAR)
        .addValue("yesToken", m.yesToken(), Types.VARCHAR)
        .addValue("seriesTicker", m.seriesTicker(), Types.VARCHAR)
        .addValue("status", m.status().name())
        .addValue("yesBid", m.yesBid(), Types.NUMERIC)
        .addValue("yesAsk", m.yesAsk(), Types.NUMERIC)
        .addValue("lastPrice", m.lastPrice(), Types.NUMERIC)
        .addValue("volume24h", m.volume24h(), Types.NUMERIC)
        .addValue("volumeTotal", m.volumeTotal(), Types.NUMERIC)
        .addValue("openedAt", utc(m.openedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
        .addValue("closesAt", utc(m.closesAt()), Types.TIMESTAMP_WITH_TIMEZONE)
        .addValue("yesPayout", m.yesPayout(), Types.NUMERIC)
        .addValue("resolvedAt", utc(m.resolvedAt()), Types.TIMESTAMP_WITH_TIMEZONE);
  }

  private static String cut(String value, int max) {
    return value == null || value.length() <= max ? value : value.substring(0, max);
  }

  /** These URLs end up in the page, so anything that is not plain https is dropped. */
  private static String https(String url) {
    return url != null && url.startsWith("https://") && url.length() <= 1000 ? url : null;
  }

  private static OffsetDateTime utc(Instant instant) {
    return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
  }
}
