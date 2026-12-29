package com.papermarkets.market.adapter;

import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.providers")
public record ProviderProperties(
    Duration connectTimeout,
    Duration readTimeout,
    Retry retry,
    Polymarket polymarket,
    Kalshi kalshi) {

  public record Retry(int attempts, Duration firstDelay) {}

  public record Polymarket(String gammaUrl, String clobUrl, String dataUrl, int discoverPages) {}

  public record Kalshi(
      String url, int discoverPages, Duration requestGap, BigDecimal minDailyVolume) {}
}
