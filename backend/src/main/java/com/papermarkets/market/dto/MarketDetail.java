package com.papermarkets.market.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.papermarkets.market.Market;
import java.math.BigDecimal;
import java.time.Instant;

public record MarketDetail(
    @JsonUnwrapped MarketSummary summary,
    String description,
    String sourceUrl,
    BigDecimal volumeTotal,
    BigDecimal yesPayout,
    Instant resolvedAt) {

  public static MarketDetail of(Market m) {
    return new MarketDetail(
        MarketSummary.of(m),
        m.getDescription(),
        m.getSourceUrl(),
        m.getVolumeTotal(),
        m.getYesPayout(),
        m.getResolvedAt());
  }
}
