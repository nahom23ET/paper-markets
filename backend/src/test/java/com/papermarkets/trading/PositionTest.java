package com.papermarkets.trading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.papermarkets.common.ApiException;
import com.papermarkets.market.Outcome;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PositionTest {

  private final Position position = new Position(1, 1, Outcome.YES);

  private static BigDecimal n(String value) {
    return new BigDecimal(value);
  }

  @Test
  void profitUsesTheAverageCost() {
    position.add(n("10"), n("4.0000"));
    position.add(n("10"), n("6.0000"));
    assertThat(position.remove(n("5"), n("3.5000"))).isEqualByComparingTo("1");
    assertThat(position.getQuantity()).isEqualByComparingTo("15");
    assertThat(position.getCost()).isEqualByComparingTo("7.5");
    assertThat(position.getRealizedPnl()).isEqualByComparingTo("1");
  }

  @Test
  void roundingNeverLeavesCostBehind() {
    position.add(n("3"), n("1.0000"));
    position.remove(n("1"), n("0.3333"));
    position.remove(n("1"), n("0.3333"));
    position.remove(n("1"), n("0.3334"));
    assertThat(position.getQuantity()).isZero();
    assertThat(position.getCost()).isZero();
    assertThat(position.getRealizedPnl()).isZero();
  }

  @Test
  void cannotSellMoreThanItHolds() {
    position.add(n("3"), n("1.0000"));
    assertThatThrownBy(() -> position.remove(n("3.01"), n("1"))).isInstanceOf(ApiException.class);
  }
}
