package com.papermarkets.settlement;

import com.papermarkets.common.Jobs;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
@Order(2)
class SettlementJob implements Jobs.Task {

  private final SettlementService settlement;
  private final Jobs jobs;

  SettlementJob(SettlementService settlement, Jobs jobs) {
    this.jobs = jobs;
    this.settlement = settlement;
  }

  @Scheduled(initialDelay = 30, fixedDelay = 60, timeUnit = TimeUnit.SECONDS)
  void run() {
    jobs.run("settlement", Duration.ofSeconds(50), settlement::run);
  }

  @Override
  public void runDueWork() {
    run();
  }
}
