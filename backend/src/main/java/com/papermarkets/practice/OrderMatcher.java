package com.papermarkets.practice;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Price-time priority matching as a pure function: no database, no clock, no side effects. The
 * caller passes the opposite side of the book, best price first and oldest first within a price.
 */
final class OrderMatcher {

  /** An order that is about to enter the book. */
  record Incoming(long userId, BookSide side, BigDecimal yesPrice, long quantity) {}

  /** An order that already rests in the book. */
  record Resting(long orderId, long userId, BigDecimal yesPrice, long remaining) {}

  /** The resting order was there first, so its price counts. */
  record Match(long restingOrderId, BigDecimal yesPrice, long quantity) {}

  /**
   * @param stoppedAtOwnOrder matching ended because the next order belongs to the same user
   */
  record Result(List<Match> matches, long remaining, boolean stoppedAtOwnOrder) {}

  private OrderMatcher() {}

  static Result match(Incoming incoming, List<Resting> opposite) {
    List<Match> matches = new ArrayList<>();
    long remaining = incoming.quantity();
    for (Resting resting : opposite) {
      if (remaining == 0 || !incoming.side().accepts(incoming.yesPrice(), resting.yesPrice())) {
        break;
      }
      if (resting.userId() == incoming.userId()) {
        return new Result(matches, remaining, true);
      }
      long quantity = Math.min(remaining, resting.remaining());
      matches.add(new Match(resting.orderId(), resting.yesPrice(), quantity));
      remaining -= quantity;
    }
    return new Result(matches, remaining, false);
  }
}
