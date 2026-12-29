package com.papermarkets.common;

import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Decides if a background job may run now. A server that stays on runs every job on time. Some
 * hosts freeze a server as soon as no request is running, and start it again for the next visitor.
 * There a job only starts while a request keeps the server awake, and all servers share one
 * timetable.
 */
@Component
public class Jobs {

  /** A job that also has to run while nobody visits. */
  public interface Task {
    void runDueWork();
  }

  private static final Logger log = LoggerFactory.getLogger(Jobs.class);

  private final boolean sleeps;
  private final Activity activity;
  private final JdbcClient jdbc;

  Jobs(@Value("${app.server-sleeps}") boolean sleeps, Activity activity, JdbcClient jdbc) {
    this.sleeps = sleeps;
    this.activity = activity;
    this.jdbc = jdbc;
  }

  /** For work that only concerns this server, such as its own streams. */
  public void whileAwake(Runnable job) {
    if (!sleeps || activity.isBusy()) {
      job.run();
    }
  }

  /** Where servers sleep, the job starts at most once per {@code gap} on all servers together. */
  public void run(String name, Duration gap, Runnable job) {
    if (!sleeps || (activity.isBusy() && claim(name, gap))) {
      job.run();
    }
  }

  static void runAll(List<Task> tasks) {
    for (Task task : tasks) {
      try {
        task.runDueWork();
      } catch (RuntimeException e) {
        // One broken job must not hold up the others.
        log.error("{} failed", task.getClass().getSimpleName(), e);
      }
    }
  }

  /** A start time in the future means a clock was set back, so it does not count. */
  boolean claim(String name, Duration gap) {
    return jdbc.sql(
                """
                INSERT INTO job_runs (name, started_at) VALUES (:name, now())
                ON CONFLICT (name) DO UPDATE SET started_at = now()
                WHERE job_runs.started_at <= now() - make_interval(secs => :seconds)
                   OR job_runs.started_at > now() + interval '1 minute'
                """)
            .param("name", name)
            .param("seconds", (double) gap.toSeconds())
            .update()
        == 1;
  }
}
