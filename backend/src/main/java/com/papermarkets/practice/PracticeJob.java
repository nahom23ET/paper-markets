package com.papermarkets.practice;

import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class PracticeJob {

  private final PracticeMarketService practice;
  private final PracticeBots bots;

  PracticeJob(PracticeMarketService practice, PracticeBots bots) {
    this.bots = bots;
    this.practice = practice;
  }

  @Scheduled(initialDelay = 40, fixedDelay = 300, timeUnit = TimeUnit.SECONDS)
  void copy() {
    practice.copyRealMarkets();
  }

  @Scheduled(initialDelay = 45, fixedDelay = 60, timeUnit = TimeUnit.SECONDS)
  void settle() {
    practice.settleResolved();
  }

  @Scheduled(initialDelay = 50, fixedDelay = 60, timeUnit = TimeUnit.SECONDS)
  void quote() {
    bots.quoteAll();
  }

  @Scheduled(initialDelay = 10, fixedDelay = 60, timeUnit = TimeUnit.MINUTES)
  void tidy() {
    bots.forgetOldQuotes();
  }
}
