package com.papermarkets.common;

import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Called on a schedule where the server sleeps, so results are paid out even when nobody visits.
 * The host does not route this address to the internet. Calling it more often changes nothing,
 * because each job still keeps its own minimum gap.
 */
@RestController
@ConditionalOnProperty(name = "app.server-sleeps", havingValue = "true")
class WakeController {

  static final String PATH = "/internal/wake";

  private final List<Jobs.Task> tasks;

  /** Spring sorts the tasks by their {@code @Order}. */
  WakeController(List<Jobs.Task> tasks) {
    this.tasks = tasks;
  }

  @PostMapping(PATH)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void wake() {
    Jobs.runAll(tasks);
  }
}
