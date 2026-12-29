package com.papermarkets.common;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Token buckets in memory. That is enough for one server. Several servers would need a shared
 * store.
 */
@Component
public class RateLimiter {

  @ConfigurationProperties("app.rate-limit")
  public record Limits(
      int requestsPerMinute,
      int loginsPerMinute,
      int signupsPerHour,
      int tradesPerMinute,
      int demosPerDay) {}

  private final Limits limits;
  private final Cache<String, Bucket> buckets =
      Caffeine.newBuilder().maximumSize(50_000).expireAfterAccess(Duration.ofDays(1)).build();

  public RateLimiter(Limits limits) {
    this.limits = limits;
  }

  public void checkRequest(String ip) {
    check("request:" + ip, limits.requestsPerMinute(), Duration.ofMinutes(1));
  }

  /** Limits one address, and also one username, which stops slow guessing from many addresses. */
  public void checkLogin(String ip, String username) {
    check("login-ip:" + ip, limits.loginsPerMinute(), Duration.ofMinutes(1));
    check(
        "login-user:" + username.toLowerCase(),
        limits.loginsPerMinute() * 2,
        Duration.ofMinutes(15));
  }

  public void checkSignup(String ip) {
    check("signup:" + ip, limits.signupsPerHour(), Duration.ofHours(1));
  }

  /** Demo accounts need no name or password, so there is also a limit for everybody together. */
  public void checkDemo(String ip) {
    check("demo-ip:" + ip, Math.ceilDiv(limits.demosPerDay(), 20), Duration.ofHours(1));
    check("demo", limits.demosPerDay(), Duration.ofDays(1));
  }

  public void checkTrade(long userId) {
    check("trade:" + userId, limits.tradesPerMinute(), Duration.ofMinutes(1));
  }

  private void check(String key, int capacity, Duration period) {
    Bucket bucket =
        buckets.get(
            key,
            k ->
                Bucket.builder()
                    // Not the wall clock: if that is set back, buckets would stop refilling.
                    .withNanosecondPrecision()
                    .addLimit(l -> l.capacity(capacity).refillGreedy(capacity, period))
                    .build());
    ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
    if (!probe.isConsumed()) {
      long seconds = Math.ceilDiv(probe.getNanosToWaitForRefill(), 1_000_000_000L);
      throw new RateLimitedException(seconds);
    }
  }
}
