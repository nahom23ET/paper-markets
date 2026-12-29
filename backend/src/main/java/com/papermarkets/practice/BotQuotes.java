package com.papermarkets.practice;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;

/** Where a practice bot wants its orders: a few levels on both sides of the real price. */
final class BotQuotes {

  /** One order the bot wants, seen from the Yes side. */
  record Quote(BookSide side, BigDecimal yesPrice) {}

  private static final long[] SIZES = {50, 100, 150};
  private static final BigDecimal TICK = new BigDecimal("0.01");
  private static final BigDecimal MAX_HALF_SPREAD = new BigDecimal("0.03");
  private static final BigDecimal LOWEST = new BigDecimal("0.01");
  private static final BigDecimal HIGHEST = new BigDecimal("0.99");

  private BotQuotes() {}

  /** Orders and their sizes. Empty when there is no real price on both sides. */
  static Map<Quote, Long> around(BigDecimal realBid, BigDecimal realAsk) {
    Map<Quote, Long> wanted = new LinkedHashMap<>();
    if (realBid == null || realAsk == null || realBid.compareTo(realAsk) > 0) {
      return wanted;
    }
    BigDecimal two = BigDecimal.valueOf(2);
    BigDecimal middle = realBid.add(realAsk).divide(two, 6, RoundingMode.HALF_UP);
    // Never closer than one cent, so there is always room for a person to offer a better price.
    BigDecimal half =
        realAsk
            .subtract(realBid)
            .divide(two, 6, RoundingMode.HALF_UP)
            .max(TICK)
            .min(MAX_HALF_SPREAD);
    BigDecimal bid = middle.subtract(half).setScale(2, RoundingMode.FLOOR);
    BigDecimal ask = middle.add(half).setScale(2, RoundingMode.CEILING);
    for (long size : SIZES) {
      if (bid.compareTo(LOWEST) >= 0) {
        wanted.put(new Quote(BookSide.BID, bid), size);
      }
      if (ask.compareTo(HIGHEST) <= 0) {
        wanted.put(new Quote(BookSide.ASK, ask), size);
      }
      bid = bid.subtract(TICK);
      ask = ask.add(TICK);
    }
    return wanted;
  }
}
