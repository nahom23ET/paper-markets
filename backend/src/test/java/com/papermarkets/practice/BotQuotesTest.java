package com.papermarkets.practice;

import static org.assertj.core.api.Assertions.assertThat;

import com.papermarkets.practice.BotQuotes.Quote;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class BotQuotesTest {

  private static List<String> prices(String bid, String ask, BookSide side) {
    return BotQuotes.around(new BigDecimal(bid), new BigDecimal(ask)).keySet().stream()
        .filter(q -> q.side() == side)
        .map(Quote::yesPrice)
        .map(BigDecimal::toPlainString)
        .toList();
  }

  @Test
  void staysAtLeastTwoCentsApart() {
    assertThat(prices("0.415", "0.416", BookSide.BID)).containsExactly("0.40", "0.39", "0.38");
    assertThat(prices("0.415", "0.416", BookSide.ASK)).containsExactly("0.43", "0.44", "0.45");
  }

  @Test
  void doesNotCopyAVeryWideSpread() {
    assertThat(prices("0.20", "0.60", BookSide.BID)).startsWith("0.37");
    assertThat(prices("0.20", "0.60", BookSide.ASK)).startsWith("0.43");
  }

  @Test
  void neverLeavesTheAllowedPrices() {
    assertThat(prices("0.01", "0.03", BookSide.BID)).containsExactly("0.01");
    assertThat(prices("0.98", "0.99", BookSide.ASK)).isEmpty();
  }

  @Test
  void needsARealPriceOnBothSides() {
    assertThat(BotQuotes.around(null, new BigDecimal("0.40"))).isEmpty();
    assertThat(BotQuotes.around(new BigDecimal("0.40"), null)).isEmpty();
  }
}
