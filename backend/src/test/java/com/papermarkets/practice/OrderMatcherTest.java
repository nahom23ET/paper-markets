package com.papermarkets.practice;

import static org.assertj.core.api.Assertions.assertThat;

import com.papermarkets.market.Outcome;
import com.papermarkets.market.Side;
import com.papermarkets.practice.OrderMatcher.Incoming;
import com.papermarkets.practice.OrderMatcher.Match;
import com.papermarkets.practice.OrderMatcher.Resting;
import com.papermarkets.practice.OrderMatcher.Result;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class OrderMatcherTest {

  private static BigDecimal p(String price) {
    return new BigDecimal(price);
  }

  private static Incoming bid(String price, long quantity) {
    return new Incoming(1, BookSide.BID, p(price), quantity);
  }

  @Test
  void fillsBestPriceFirstThenOldestAtTheRestingPrice() {
    Result result =
        OrderMatcher.match(
            bid("0.55", 25),
            List.of(
                new Resting(12, 2, p("0.50"), 10),
                new Resting(10, 3, p("0.52"), 10),
                new Resting(11, 4, p("0.52"), 10)));
    assertThat(result.matches())
        .containsExactly(
            new Match(12, p("0.50"), 10),
            new Match(10, p("0.52"), 10),
            new Match(11, p("0.52"), 5));
    assertThat(result.remaining()).isZero();
  }

  @Test
  void leavesTheRestWhenPricesDoNotCross() {
    Result result =
        OrderMatcher.match(
            bid("0.51", 25),
            List.of(new Resting(1, 2, p("0.50"), 10), new Resting(2, 2, p("0.52"), 10)));
    assertThat(result.matches()).hasSize(1);
    assertThat(result.remaining()).isEqualTo(15);
    assertThat(result.stoppedAtOwnOrder()).isFalse();
  }

  @Test
  void anAskAcceptsItsLimitOrMore() {
    Incoming ask = new Incoming(1, BookSide.ASK, p("0.40"), 5);
    assertThat(OrderMatcher.match(ask, List.of(new Resting(1, 2, p("0.40"), 5))).matches())
        .hasSize(1);
    assertThat(OrderMatcher.match(ask, List.of(new Resting(1, 2, p("0.39"), 5))).matches())
        .isEmpty();
  }

  @Test
  void neverTradesWithTheSameUser() {
    Result result =
        OrderMatcher.match(
            bid("0.60", 30),
            List.of(
                new Resting(1, 2, p("0.50"), 10),
                new Resting(2, 1, p("0.51"), 10),
                new Resting(3, 2, p("0.52"), 10)));
    // Skipping the own order would give the third one a better place than it has.
    assertThat(result.matches()).containsExactly(new Match(1, p("0.50"), 10));
    assertThat(result.stoppedAtOwnOrder()).isTrue();
    assertThat(result.remaining()).isEqualTo(20);
  }

  @Test
  void bothOutcomesMapOntoOneBook() {
    assertThat(BookSide.of(Outcome.YES, Side.BUY)).isEqualTo(BookSide.BID);
    assertThat(BookSide.of(Outcome.NO, Side.SELL)).isEqualTo(BookSide.BID);
    assertThat(BookSide.of(Outcome.YES, Side.SELL)).isEqualTo(BookSide.ASK);
    assertThat(BookSide.of(Outcome.NO, Side.BUY)).isEqualTo(BookSide.ASK);
    assertThat(BookSide.yesPrice(Outcome.NO, p("0.40"))).isEqualByComparingTo("0.60");
  }
}
