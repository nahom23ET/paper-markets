package com.papermarkets.account;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Credits have 4 decimals. When a result has more, the rounding never favours the trader. */
public final class Money {

  public static final int SCALE = 4;

  private Money() {}

  public static BigDecimal cost(BigDecimal price, BigDecimal quantity) {
    return price.multiply(quantity).setScale(SCALE, RoundingMode.UP);
  }

  public static BigDecimal proceeds(BigDecimal price, BigDecimal quantity) {
    return price.multiply(quantity).setScale(SCALE, RoundingMode.DOWN);
  }
}
