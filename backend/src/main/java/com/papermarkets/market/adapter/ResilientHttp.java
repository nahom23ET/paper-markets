package com.papermarkets.market.adapter;

import com.papermarkets.market.MarketSource;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.function.Function;
import java.util.function.Supplier;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * HTTP access to one exchange with a timeout, retries and a circuit breaker.
 *
 * <p>The breaker wraps the retry, so one failed call counts once however often it was retried, and
 * an open breaker stops the retries too.
 */
public class ResilientHttp {

  private final MarketSource source;
  private final RestClient client;
  private final Retry retry;
  private final CircuitBreaker breaker;

  public ResilientHttp(
      MarketSource source, String baseUrl, RestClient.Builder builder, ProviderProperties config) {
    this.source = source;
    var requests =
        new JdkClientHttpRequestFactory(
            HttpClient.newBuilder().connectTimeout(config.connectTimeout()).build());
    requests.setReadTimeout(config.readTimeout());
    this.client =
        builder
            .baseUrl(baseUrl)
            .requestFactory(requests)
            .defaultHeader("User-Agent", "paper-markets/1.0")
            .defaultHeader("Accept", "application/json")
            .build();
    this.retry =
        Retry.of(
            source + " " + baseUrl,
            RetryConfig.custom()
                .maxAttempts(config.retry().attempts())
                .intervalFunction(
                    IntervalFunction.ofExponentialRandomBackoff(config.retry().firstDelay(), 2.0))
                .retryOnException(ResilientHttp::isTransient)
                .build());
    this.breaker =
        CircuitBreaker.of(
            source + " " + baseUrl,
            CircuitBreakerConfig.custom()
                .slidingWindowSize(20)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(20))
                .permittedNumberOfCallsInHalfOpenState(2)
                .ignoreException(e -> !isTransient(e))
                .build());
  }

  /** A 4xx other than 429 is our mistake or a missing resource. Asking again would not help. */
  static boolean isTransient(Throwable e) {
    return !(e instanceof HttpClientErrorException http) || http.getStatusCode().value() == 429;
  }

  public <T> T call(Function<RestClient, T> request) {
    Supplier<T> withRetry = Retry.decorateSupplier(retry, () -> request.apply(client));
    try {
      return breaker.executeSupplier(withRetry);
    } catch (RuntimeException e) {
      throw new ProviderUnavailableException(source, e);
    }
  }

  CircuitBreaker breaker() {
    return breaker;
  }
}
