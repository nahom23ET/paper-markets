package com.papermarkets.practice.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** The book is always from the Yes side, and orders at one price are added up. No names. */
public record PracticeMarketDetail(
    PracticeMarketSummary market, List<Level> bids, List<Level> asks, List<Fill> recentFills) {

  /** {@code bots} is true when only practice bots offer this price. */
  public record Level(BigDecimal price, long size, boolean bots) {}

  public record Fill(BigDecimal yesPrice, long quantity, String kind, Instant createdAt) {}
}
