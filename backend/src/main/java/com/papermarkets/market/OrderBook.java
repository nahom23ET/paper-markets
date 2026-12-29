package com.papermarkets.market;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * A snapshot of one market's book, always from the Yes side. Buying No at p is the same as selling
 * Yes at 1 - p, so the No side is derived and never stored.
 *
 * @param bids Yes bids, best (highest) first
 * @param asks Yes asks, best (lowest) first
 * @param fetchedAt when this server received the book from the exchange
 */
public record OrderBook(List<Level> bids, List<Level> asks, Instant fetchedAt) {

  public record Level(BigDecimal price, BigDecimal size) {

    public Level mirrored() {
      return new Level(BigDecimal.ONE.subtract(price), size);
    }

    private boolean isTradable() {
      return price.signum() > 0 && price.compareTo(BigDecimal.ONE) < 0 && size.signum() > 0;
    }
  }

  /** Sorts the levels and drops any that cannot trade in a 0 to 1 market. */
  public static OrderBook of(List<Level> bids, List<Level> asks, Instant fetchedAt) {
    Comparator<Level> byPrice = Comparator.comparing(Level::price);
    return new OrderBook(
        bids.stream().filter(Level::isTradable).sorted(byPrice.reversed()).toList(),
        asks.stream().filter(Level::isTradable).sorted(byPrice).toList(),
        fetchedAt);
  }

  public Optional<Level> bestBid() {
    return bids.stream().findFirst();
  }

  public Optional<Level> bestAsk() {
    return asks.stream().findFirst();
  }

  /**
   * The best level a taker on this side would trade against, priced in that outcome's own terms.
   */
  public Optional<Level> bestFor(Outcome outcome, Side side) {
    boolean hitsAsks = (outcome == Outcome.YES) == (side == Side.BUY);
    Optional<Level> yesLevel = hitsAsks ? bestAsk() : bestBid();
    return outcome == Outcome.YES ? yesLevel : yesLevel.map(Level::mirrored);
  }

  public OrderBook top(int depth) {
    return new OrderBook(
        bids.stream().limit(depth).toList(), asks.stream().limit(depth).toList(), fetchedAt);
  }
}
