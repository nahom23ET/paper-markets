package com.papermarkets.market;

public enum MarketStatus {
  OPEN,
  /** Trading is halted at the source but may resume. */
  PAUSED,
  /** Trading is over and the result is not final yet. */
  CLOSED,
  /** The result is final and will not change. */
  RESOLVED
}
