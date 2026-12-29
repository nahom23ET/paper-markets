package com.papermarkets.market;

import com.papermarkets.common.Jobs;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/** Turned off in tests, which call the services directly. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
@Order(1)
class MarketSyncJob implements Jobs.Task {

  /** Only matters where servers sleep: see {@link Jobs}. */
  private static final Duration SYNC_GAP = Duration.ofMinutes(5);

  private final MarketSyncService sync;
  private final PriceStreamService stream;
  private final QuoteService quotes;
  private final MarketRepository markets;
  private final Jobs jobs;

  MarketSyncJob(
      MarketSyncService sync,
      PriceStreamService stream,
      QuoteService quotes,
      MarketRepository markets,
      Jobs jobs) {
    this.jobs = jobs;
    this.quotes = quotes;
    this.markets = markets;
    this.sync = sync;
    this.stream = stream;
  }

  /** Several threads, so a slow sync never holds up live prices. */
  @Bean
  ThreadPoolTaskScheduler taskScheduler() {
    ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
    scheduler.setPoolSize(5);
    scheduler.setThreadNamePrefix("job-");
    return scheduler;
  }

  @Scheduled(initialDelay = 1, fixedDelay = 120, timeUnit = TimeUnit.SECONDS)
  void polymarket() {
    jobs.run("sync-polymarket", SYNC_GAP, () -> sync.sync(MarketSource.POLYMARKET));
  }

  @Scheduled(initialDelay = 1, fixedDelay = 120, timeUnit = TimeUnit.SECONDS)
  void kalshi() {
    jobs.run("sync-kalshi", SYNC_GAP, () -> sync.sync(MarketSource.KALSHI));
  }

  @Scheduled(initialDelay = 60, fixedDelay = 21_600, timeUnit = TimeUnit.SECONDS)
  void cleanUp() {
    jobs.run("clean-up", Duration.ofHours(6), sync::deleteForgotten);
  }

  @Scheduled(fixedDelay = 3, timeUnit = TimeUnit.SECONDS)
  void prices() {
    jobs.whileAwake(stream::publishChanges);
  }

  /** Keeps portfolios and the leaderboard close to the real prices. */
  @Scheduled(initialDelay = 20, fixedDelay = 20, timeUnit = TimeUnit.SECONDS)
  void heldMarkets() {
    jobs.run(
        "held-markets",
        Duration.ofSeconds(15),
        () -> quotes.refresh(markets.findHeld().stream().filter(Market::isOpen).toList()));
  }

  @Scheduled(fixedDelay = 5, timeUnit = TimeUnit.SECONDS)
  void heartbeat() {
    jobs.whileAwake(stream::heartbeat);
  }

  @Override
  public void runDueWork() {
    polymarket();
    kalshi();
    heldMarkets();
    cleanUp();
  }
}
