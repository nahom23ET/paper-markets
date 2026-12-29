package com.papermarkets.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import org.junit.jupiter.api.Test;

class RateLimiterTest {

  private final RateLimiter limiter = new RateLimiter(new RateLimiter.Limits(100, 3, 2, 5));

  @Test
  void stopsAnAddressThatKeepsTryingAndLeavesOthersAlone() {
    for (int i = 0; i < 3; i++) {
      limiter.checkLogin("1.1.1.1", "user" + i);
    }
    var blocked =
        catchThrowableOfType(
            RateLimitedException.class, () -> limiter.checkLogin("1.1.1.1", "user9"));
    assertThat(blocked.retryAfterSeconds()).isBetween(1L, 60L);
    assertThatCode(() -> limiter.checkLogin("2.2.2.2", "user9")).doesNotThrowAnyException();
  }

  @Test
  void stopsGuessingOneUsernameFromManyAddresses() {
    for (int i = 0; i < 6; i++) {
      limiter.checkLogin("10.0.0." + i, "Victim");
    }
    assertThat(
            catchThrowableOfType(
                RateLimitedException.class, () -> limiter.checkLogin("10.0.0.99", "victim")))
        .isNotNull();
  }
}
