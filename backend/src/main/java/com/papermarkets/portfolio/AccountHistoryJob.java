package com.papermarkets.portfolio;

import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class AccountHistoryJob {

  private final AccountHistoryService history;

  AccountHistoryJob(AccountHistoryService history) {
    this.history = history;
  }

  @Scheduled(initialDelay = 2, fixedDelay = 15, timeUnit = TimeUnit.MINUTES)
  void remember() {
    history.takeSnapshots();
    history.thinOut();
  }
}
