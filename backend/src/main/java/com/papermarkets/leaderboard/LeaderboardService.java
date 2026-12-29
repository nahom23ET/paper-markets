package com.papermarkets.leaderboard;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.papermarkets.account.LedgerService;
import com.papermarkets.common.PageResponse;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Ranks everyone who has traded by cash plus open positions at the price they could be sold for.
 */
@Service
public class LeaderboardService {

  private record PageKey(int page, int size) {}

  private final JdbcClient jdbc;

  /** Valuing every account is the most expensive query here, and the page is public. */
  private final Cache<PageKey, PageResponse<LeaderboardEntry>> pages;

  LeaderboardService(JdbcClient jdbc, @Value("${app.leaderboard-cache}") Duration cacheFor) {
    this.jdbc = jdbc;
    this.pages = Caffeine.newBuilder().maximumSize(200).expireAfterWrite(cacheFor).build();
  }

  public PageResponse<LeaderboardEntry> page(int page, int size) {
    return pages.get(new PageKey(page, size), this::load);
  }

  private PageResponse<LeaderboardEntry> load(PageKey key) {
    List<LeaderboardEntry> items =
        jdbc.sql(
                """
                SELECT rank() OVER (ORDER BY e.value DESC) AS rank, u.username,
                       e.value AS account_value, e.value - :start AS profit
                FROM (
                    SELECT a.user_id, a.balance + COALESCE(p.value, 0) AS value
                    FROM accounts a
                    LEFT JOIN (
                        SELECT user_id, sum(value) AS value FROM position_values
                        WHERE quantity > 0 GROUP BY user_id
                    ) p ON p.user_id = a.user_id
                    WHERE a.kind = 'MAIN'
                      AND EXISTS (SELECT 1 FROM trades t WHERE t.user_id = a.user_id)
                ) e
                JOIN users u ON u.id = e.user_id AND u.kind = 'PERSON'
                ORDER BY e.value DESC, u.id
                LIMIT :size OFFSET :offset
                """)
            .param("start", LedgerService.STARTING_CREDITS)
            .param("size", key.size())
            .param("offset", (long) key.page() * key.size())
            .query(LeaderboardEntry.class)
            .list();
    long total =
        jdbc.sql(
                "SELECT count(*) FROM users u WHERE u.kind = 'PERSON' AND EXISTS (SELECT 1 FROM trades t WHERE t.user_id = u.id)")
            .query(Long.class)
            .single();
    return PageResponse.of(items, key.page(), key.size(), total);
  }
}
