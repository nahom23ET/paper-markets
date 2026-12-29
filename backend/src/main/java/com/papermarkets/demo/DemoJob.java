package com.papermarkets.demo;

import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class DemoJob {

  private final DemoService demo;

  DemoJob(DemoService demo) {
    this.demo = demo;
  }

  @Scheduled(initialDelay = 1, fixedDelay = 180, timeUnit = TimeUnit.MINUTES)
  void prepare() {
    demo.prepare();
  }
}
