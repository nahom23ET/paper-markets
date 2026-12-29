package com.papermarkets.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.papermarkets.IntegrationTest;
import jakarta.servlet.FilterChain;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class JobsIT {

  private static final Duration GAP = Duration.ofMinutes(5);

  @Autowired JdbcClient jdbc;
  @Autowired MockMvc mvc;

  private final Activity activity = new Activity();
  private final AtomicInteger runs = new AtomicInteger();
  private final String name = "test-" + UUID.randomUUID();

  private void duringARequest(Runnable work) throws Exception {
    FilterChain chain = (request, response) -> work.run();
    activity.doFilter(new MockHttpServletRequest("GET", "/"), new MockHttpServletResponse(), chain);
  }

  @Test
  void aServerThatStaysOnRunsEveryJob() {
    Jobs jobs = new Jobs(false, activity, jdbc);
    jobs.run(name, GAP, runs::incrementAndGet);
    jobs.run(name, GAP, runs::incrementAndGet);
    jobs.whileAwake(runs::incrementAndGet);
    assertThat(runs).hasValue(3);
  }

  @Test
  void aSleepingServerOnlyWorksDuringARequestAndKeepsTheGap() throws Exception {
    Jobs jobs = new Jobs(true, activity, jdbc);
    jobs.run(name, GAP, runs::incrementAndGet);
    jobs.whileAwake(runs::incrementAndGet);
    assertThat(runs).hasValue(0);

    duringARequest(() -> {
      jobs.run(name, GAP, runs::incrementAndGet);
      jobs.run(name, GAP, runs::incrementAndGet);
    });
    assertThat(runs).hasValue(1);

    jdbc.sql("UPDATE job_runs SET started_at = now() - interval '6 minutes' WHERE name = ?")
        .param(name)
        .update();
    duringARequest(() -> jobs.run(name, GAP, runs::incrementAndGet));
    assertThat(runs).hasValue(2);
    assertThat(activity.isBusy()).isFalse();
  }

  @Test
  void aSleepingServerCatchesUpAsSoonAsSomebodyVisits() throws Exception {
    Jobs jobs = new Jobs(true, activity, jdbc);
    Jobs.Task task = () -> jobs.run(name, GAP, runs::incrementAndGet);
    SleepingServerJob job = new SleepingServerJob(jobs, List.of(task));
    job.catchUp();
    assertThat(runs).hasValue(0);
    duringARequest(job::catchUp);
    duringARequest(job::catchUp);
    assertThat(runs).hasValue(1);
  }

  @Test
  void severalServersStartAJobOnce() throws Exception {
    Jobs jobs = new Jobs(true, activity, jdbc);
    try (ExecutorService servers = Executors.newFixedThreadPool(8)) {
      long claimed =
          servers
              .invokeAll(
                  IntStream.range(0, 8)
                      .<java.util.concurrent.Callable<Boolean>>mapToObj(
                          i -> () -> jobs.claim(name, GAP))
                      .toList())
              .stream()
              .filter(future -> future.resultNow())
              .count();
      assertThat(claimed).isEqualTo(1);
    }
  }

  @Test
  void aBrokenJobDoesNotStopTheNext() {
    Jobs.Task broken =
        () -> {
          throw new IllegalStateException("broken on purpose");
        };
    Jobs.runAll(List.of(broken, runs::incrementAndGet));
    assertThat(runs).hasValue(1);
  }

  @Test
  void theWakeAddressDoesNotExistOnAServerThatStaysOn() throws Exception {
    mvc.perform(post(WakeController.PATH)).andExpect(status().is4xxClientError());
  }
}
