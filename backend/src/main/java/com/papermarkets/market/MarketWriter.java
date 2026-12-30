package com.papermarkets.market;

import com.papermarkets.market.OrderBook.Level;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Upserts exchange data in one batch. A resolved market is final and is never written again. */
@Repository
public class MarketWriter {

  private static final String UPSERT =
      """
      INSERT INTO markets (source, external_id, event_title, title, description, category, sport,
          yes_label, no_label, image_url, logo_url, other_logo_url, source_url, yes_token, series_ticker, status,
          yes_bid, yes_ask, last_price, volume_24h, volume_total, opened_at, closes_at,
          yes_payout, resolved_at, synced_at)
      VALUES (:source, :externalId, :eventTitle, :title, :description,
          COALESCE(:category, 'OTHER'), :sport, :yesLabel, :noLabel, :imageUrl, :logoUrl,
          :otherLogoUrl, :sourceUrl, :yesToken,
          :seriesTicker, :status, :yesBid, :yesAsk, :lastPrice, COALESCE(:volume24h, 0),
          COALESCE(:volumeTotal, 0), :openedAt, :closesAt, :yesPayout, :resolvedAt, now())
      ON CONFLICT (source, external_id) DO UPDATE SET
          event_title = COALESCE(EXCLUDED.event_title, markets.event_title),
          title = EXCLUDED.title,
          description = EXCLUDED.description,
          category = COALESCE(:category, markets.category),
          sport = COALESCE(EXCLUDED.sport, markets.sport),
          yes_label = EXCLUDED.yes_label,
          no_label = EXCLUDED.no_label,
          image_url = EXCLUDED.image_url,
          logo_url = COALESCE(EXCLUDED.logo_url, markets.logo_url),
          other_logo_url = CASE WHEN EXCLUDED.logo_url IS NULL
              THEN markets.other_logo_url ELSE EXCLUDED.other_logo_url END,
          source_url = COALESCE(EXCLUDED.source_url, markets.source_url),
          yes_token = EXCLUDED.yes_token,
          series_ticker = COALESCE(EXCLUDED.series_ticker, markets.series_ticker),
          status = EXCLUDED.status,
          yes_bid = CASE WHEN markets.quoted_at BETWEEN now() - interval '1 minute' AND now()
              THEN markets.yes_bid ELSE EXCLUDED.yes_bid END,
          yes_ask = CASE WHEN markets.quoted_at BETWEEN now() - interval '1 minute' AND now()
              THEN markets.yes_ask ELSE EXCLUDED.yes_ask END,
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

  /** Skips rows that would not change, unless their time is about to run out. */
  private static final String UPDATE_QUOTE =
      """
      UPDATE markets SET yes_bid = :yesBid, yes_ask = :yesAsk, quoted_at = now()
      WHERE id = :id AND status = 'OPEN'
        AND (yes_bid IS DISTINCT FROM :yesBid OR yes_ask IS DISTINCT FROM :yesAsk
          OR quoted_at IS NULL OR quoted_at NOT BETWEEN now() - interval '15 seconds' AND now())
      """;

  /**
   * Kalshi names no team in markets about a whole game, such as its total points. All markets of
   * one game share the middle part of their ticker (KXNBATOTAL-26DEC30NOPDET-192), so the logos
   * come from the market on who wins. Rows are locked in the same order as in the other updates.
   */
  private static final String SHARE_GAME_LOGOS =
      """
      WITH games AS (
        SELECT sport, split_part(external_id, '-', 2) AS game,
            array_agg(logo_url ORDER BY
                strpos(split_part(external_id, '-', 2), split_part(external_id, '-', 3))) AS logos
        FROM markets
        WHERE source = 'KALSHI' AND status = 'OPEN' AND sport IS NOT NULL
          AND split_part(external_id, '-', 1) LIKE '%GAME'
          AND logo_url IS NOT NULL AND other_logo_url IS NULL
        GROUP BY 1, 2
        HAVING count(*) = 2
      ), targets AS (
        SELECT m.id, g.logos
        FROM markets m
        JOIN games g ON g.sport = m.sport AND g.game = split_part(m.external_id, '-', 2)
        WHERE m.source = 'KALSHI' AND m.status = 'OPEN' AND m.logo_url IS NULL
        ORDER BY m.external_id
        FOR UPDATE OF m
      )
      UPDATE markets m SET logo_url = t.logos[1], other_logo_url = t.logos[2]
      FROM targets t WHERE m.id = t.id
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

  @Transactional
  public void shareGameLogos() {
    jdbc.update(SHARE_GAME_LOGOS, Map.of());
  }

  @Transactional
  public void updateQuotes(Collection<Market> markets, Map<Long, OrderBook> books) {
    // The same order as upsert, for the same reason.
    MapSqlParameterSource[] rows =
        markets.stream()
            .filter(m -> books.containsKey(m.getId()))
            .sorted(Comparator.comparing(Market::getSource).thenComparing(Market::getExternalId))
            .map(m -> quote(m.getId(), books.get(m.getId())))
            .toArray(MapSqlParameterSource[]::new);
    if (rows.length > 0) {
      jdbc.batchUpdate(UPDATE_QUOTE, rows);
    }
  }

  private static MapSqlParameterSource quote(long id, OrderBook book) {
    return new MapSqlParameterSource()
        .addValue("id", id)
        .addValue("yesBid", book.bestBid().map(Level::price).orElse(null), Types.NUMERIC)
        .addValue("yesAsk", book.bestAsk().map(Level::price).orElse(null), Types.NUMERIC);
  }

  private static MapSqlParameterSource parameters(MarketSnapshot m) {
    return new MapSqlParameterSource()
        .addValue("source", m.source().name())
        .addValue("externalId", m.externalId())
        .addValue("eventTitle", cut(m.eventTitle(), 500), Types.VARCHAR)
        .addValue("title", cut(m.title(), 700))
        .addValue("description", m.description(), Types.VARCHAR)
        .addValue("category", m.category() == null ? null : m.category().name(), Types.VARCHAR)
        .addValue("sport", m.sport() == null ? null : m.sport().name(), Types.VARCHAR)
        .addValue("yesLabel", cut(m.yesLabel(), 200))
        .addValue("noLabel", cut(m.noLabel(), 200))
        .addValue("imageUrl", https(m.imageUrl()), Types.VARCHAR)
        .addValue("logoUrl", https(m.logoUrl()), Types.VARCHAR)
        .addValue("otherLogoUrl", https(m.otherLogoUrl()), Types.VARCHAR)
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
