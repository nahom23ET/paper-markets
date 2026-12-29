package com.papermarkets.practice;

import com.papermarkets.market.Outcome;
import com.papermarkets.market.Side;
import java.math.BigDecimal;

/**
 * Which side of the single Yes book an order rests on. Buying No at 0.40 is the same promise as
 * selling Yes at 0.60, so both outcomes share one book and always find each other.
 */
public enum BookSide {
  BID,
  ASK;

  public static BookSide of(Outcome outcome, Side side) {
    return (outcome == Outcome.YES) == (side == Side.BUY) ? BID : ASK;
  }

  public BookSide opposite() {
    return this == BID ? ASK : BID;
  }

  /** Whether an order on this side accepts a price from the other side. */
  public boolean accepts(BigDecimal limit, BigDecimal price) {
    int comparison = price.compareTo(limit);
    return this == BID ? comparison <= 0 : comparison >= 0;
  }

  /** Converts between an outcome's own price and the Yes price. It works in both directions. */
  public static BigDecimal yesPrice(Outcome outcome, BigDecimal price) {
    return outcome == Outcome.YES ? price : BigDecimal.ONE.subtract(price);
  }
}
