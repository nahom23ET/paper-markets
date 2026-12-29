package com.papermarkets.practice;

import com.papermarkets.common.Jobs;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
@Order(3)
class PracticeJob implements Jobs.Task {

  private final PracticeMarketService practice;
  private final PracticeBots bots;
  private final Jobs jobs;

  PracticeJob(PracticeMarketService practice, PracticeBots bots, Jobs jobs) {
    this.jobs = jobs;
    this.bots = bots;
    this.practice = practice;
  }

  @Scheduled(initialDelay = 40, fixedDelay = 300, timeUnit = TimeUnit.SECONDS)
  void copy() {
    jobs.run("practice-copy", Duration.ofMinutes(4), practice::copyRealMarkets);
  }

  @Scheduled(initialDelay = 45, fixedDelay = 60, timeUnit = TimeUnit.SECONDS)
  void settle() {
    jobs.run("practice-settlement", Duration.ofSeconds(50), practice::settleResolved);
  }

  @Scheduled(initialDelay = 50, fixedDelay = 60, timeUnit = TimeUnit.SECONDS)
  void quote() {
    jobs.run("bots", Duration.ofSeconds(50), bots::quoteAll);
  }

  @Scheduled(initialDelay = 10, fixedDelay = 60, timeUnit = TimeUnit.MINUTES)
  void tidy() {
    jobs.run("bots-tidy", Duration.ofMinutes(50), bots::forgetOldQuotes);
  }

  @Override
  public void runDueWork() {
    copy();
    settle();
    quote();
    tidy();
  }
}
