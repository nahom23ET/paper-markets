package com.papermarkets.common;

import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * A server that is frozen between requests misses most of its timers. This one looks often, so the
 * first visitor after a quiet time gets fresh prices within seconds. {@link Jobs} keeps the gaps.
 */
@Component
@ConditionalOnProperty(name = "app.server-sleeps", havingValue = "true")
class SleepingServerJob {

  private final Jobs jobs;
  private final List<Jobs.Task> tasks;

  SleepingServerJob(Jobs jobs, List<Jobs.Task> tasks) {
    this.jobs = jobs;
    this.tasks = tasks;
  }

  @Scheduled(initialDelay = 1, fixedDelay = 10, timeUnit = TimeUnit.SECONDS)
  void catchUp() {
    jobs.whileAwake(() -> Jobs.runAll(tasks));
  }
}
