package com.papermarkets.market;

import java.time.Duration;

public enum HistoryRange {
  DAY(Duration.ofDays(1)),
  WEEK(Duration.ofDays(7)),
  MONTH(Duration.ofDays(30)),
  ALL(Duration.ofDays(3650));

  private final Duration length;

  HistoryRange(Duration length) {
    this.length = length;
  }

  public Duration length() {
    return length;
  }
}
