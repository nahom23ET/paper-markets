package com.papermarkets.market;

import static org.assertj.core.api.Assertions.assertThat;

import com.papermarkets.market.OrderBook.Level;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class OrderBookTest {

  private static Level level(String price, String size) {
    return new Level(new BigDecimal(price), new BigDecimal(size));
  }

  private final OrderBook book =
      OrderBook.of(
          List.of(level("0.40", "10"), level("0.41", "5")),
          List.of(level("0.45", "7"), level("0.43", "3")),
          Instant.EPOCH);

  @Test
  void sortsBestPricesFirst() {
    assertThat(book.bestBid()).contains(level("0.41", "5"));
    assertThat(book.bestAsk()).contains(level("0.43", "3"));
  }

  @Test
  void picksTheLevelATakerWouldHit() {
    assertThat(book.bestFor(Outcome.YES, Side.BUY)).contains(level("0.43", "3"));
    assertThat(book.bestFor(Outcome.YES, Side.SELL)).contains(level("0.41", "5"));
    // Buying No takes the Yes bid, selling No takes the Yes ask.
    assertThat(book.bestFor(Outcome.NO, Side.BUY)).contains(level("0.59", "5"));
    assertThat(book.bestFor(Outcome.NO, Side.SELL)).contains(level("0.57", "3"));
  }

  @Test
  void dropsLevelsThatCannotTrade() {
    OrderBook odd =
        OrderBook.of(
            List.of(level("0", "10"), level("-0.05", "10"), level("0.2", "0")),
            List.of(level("1", "10"), level("1.05", "10")),
            Instant.EPOCH);
    assertThat(odd.bids()).isEmpty();
    assertThat(odd.asks()).isEmpty();
    assertThat(odd.bestFor(Outcome.YES, Side.BUY)).isEmpty();
  }
}
