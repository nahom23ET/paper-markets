package com.papermarkets.market.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.papermarkets.market.MarketSource;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.io.IOException;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class ResilientHttpTest {

  private StubServer server;
  private ResilientHttp http;

  @BeforeEach
  void start() throws IOException {
    server = new StubServer();
    http =
        new ResilientHttp(
            MarketSource.KALSHI, server.url(), RestClient.builder(), server.properties());
  }

  @AfterEach
  void stop() {
    server.close();
  }

  private String get() {
    return http.call(client -> client.get().uri("/x").retrieve().body(String.class));
  }

  @Test
  void retriesServerErrorsAndRateLimitsUntilItWorks() {
    server.reply(503, "{}").reply(429, "{}").reply(200, "ok");
    assertThat(get()).isEqualTo("ok");
    assertThat(server.requests).hasSize(3);
  }

  @Test
  void doesNotRetryOurOwnMistakes() {
    server.reply(404, "{}");
    assertThatThrownBy(this::get).isInstanceOf(ProviderUnavailableException.class);
    assertThat(server.requests).hasSize(1);
  }

  @Test
  void givesUpOnASlowServer() {
    server.reply(200, "late", Duration.ofSeconds(2));
    long start = System.nanoTime();
    assertThatThrownBy(this::get).isInstanceOf(ProviderUnavailableException.class);
    assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(4));
    assertThat(server.requests).hasSize(3);
  }

  @Test
  void stopsCallingAServerThatKeepsFailing() {
    server.reply(500, "{}");
    for (int i = 0; i < 5; i++) {
      assertThatThrownBy(this::get).isInstanceOf(ProviderUnavailableException.class);
    }
    assertThat(http.breaker().getState()).isEqualTo(CircuitBreaker.State.OPEN);
    int before = server.requests.size();
    assertThatThrownBy(this::get).isInstanceOf(ProviderUnavailableException.class);
    assertThat(server.requests).hasSize(before);
  }
}
