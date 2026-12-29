package com.papermarkets.market;

import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/** Turned off in tests, which call the services directly. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class MarketSyncJob {

  private final MarketSyncService sync;
  private final PriceStreamService stream;
  private final QuoteService quotes;
  private final MarketRepository markets;

  MarketSyncJob(
      MarketSyncService sync,
      PriceStreamService stream,
      QuoteService quotes,
      MarketRepository markets) {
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
    sync.sync(MarketSource.POLYMARKET);
  }

  @Scheduled(initialDelay = 1, fixedDelay = 120, timeUnit = TimeUnit.SECONDS)
  void kalshi() {
    sync.sync(MarketSource.KALSHI);
  }

  @Scheduled(fixedDelay = 3, timeUnit = TimeUnit.SECONDS)
  void prices() {
    stream.publishChanges();
  }

  /** Keeps portfolios and the leaderboard close to the real prices. */
  @Scheduled(initialDelay = 20, fixedDelay = 20, timeUnit = TimeUnit.SECONDS)
  void heldMarkets() {
    quotes.refresh(markets.findHeld().stream().filter(Market::isOpen).toList());
  }

  @Scheduled(fixedDelay = 15, timeUnit = TimeUnit.SECONDS)
  void heartbeat() {
    stream.heartbeat();
  }
}
