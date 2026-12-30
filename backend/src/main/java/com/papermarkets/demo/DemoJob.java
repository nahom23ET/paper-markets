package com.papermarkets.demo;

import com.papermarkets.common.Jobs;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnBooleanProperty("app.demo.enabled")
class DemoJob {

  private final DemoService demo;
  private final Jobs jobs;

  DemoJob(DemoService demo, Jobs jobs) {
    this.jobs = jobs;
    this.demo = demo;
  }

  @Scheduled(initialDelay = 1, fixedDelay = 180, timeUnit = TimeUnit.MINUTES)
  void prepare() {
    // Each server keeps its own script.
    jobs.whileAwake(demo::prepare);
  }
}
