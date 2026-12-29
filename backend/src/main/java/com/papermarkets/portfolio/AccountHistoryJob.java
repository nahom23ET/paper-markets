package com.papermarkets.portfolio;

import com.papermarkets.common.Jobs;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
@Order(4)
class AccountHistoryJob implements Jobs.Task {

  private final AccountHistoryService history;
  private final Jobs jobs;

  AccountHistoryJob(AccountHistoryService history, Jobs jobs) {
    this.jobs = jobs;
    this.history = history;
  }

  @Scheduled(initialDelay = 2, fixedDelay = 15, timeUnit = TimeUnit.MINUTES)
  void remember() {
    jobs.run(
        "account-history",
        Duration.ofMinutes(14),
        () -> {
          history.takeSnapshots();
          history.thinOut();
        });
  }

  @Override
  public void runDueWork() {
    remember();
  }
}
