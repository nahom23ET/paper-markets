package com.papermarkets.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.papermarkets.demo.DemoScript.Action;
import com.papermarkets.demo.DemoScript.Candidate;
import com.papermarkets.demo.DemoScript.Step;
import com.papermarkets.market.Outcome;
import com.papermarkets.market.PricePoint;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class DemoScriptTest {

  private static final Instant NOW = Instant.parse("2026-12-29T12:00:00Z");

  private static List<PricePoint> history(int days, String from, String step) {
    return IntStream.range(0, days)
        .mapToObj(i ->
            new PricePoint(
                NOW.minus(Duration.ofDays(days - i)),
                new BigDecimal(from).add(new BigDecimal(step).multiply(BigDecimal.valueOf(i)))))
        .toList();
  }

  private static Candidate finished(long id) {
    return new Candidate(
        id,
        BigDecimal.valueOf(id % 2),
        NOW.minus(Duration.ofDays(1 + id % 5)),
        history(25, "0.12", "0.03"));
  }

  @Test
  void usesOnlyRealPricesAndNeverTradesAfterTheResult() {
    List<Candidate> markets = LongStream.range(1, 30).mapToObj(DemoScriptTest::finished).toList();
    DemoScript script = DemoScript.write(markets, List.of(), NOW);
    assertThat(script.steps().stream().filter(s -> s.action() == Action.BUY))
        .hasSize(DemoScript.FINISHED);
    for (Step step : script.steps()) {
      Candidate market = markets.get((int) step.marketId() - 1);
      if (step.action() == Action.PAYOUT) {
        assertThat(step.at()).isEqualTo(market.resolvedAt());
      } else {
        assertThat(step.at()).isBefore(market.resolvedAt());
        BigDecimal yes =
            step.outcome() == Outcome.YES ? step.price() : BigDecimal.ONE.subtract(step.price());
        assertThat(market.history())
            .anyMatch(p -> p.at().equals(step.at()) && p.price().compareTo(yes) == 0);
      }
    }
    assertThat(script.steps()).isSortedAccordingTo((a, b) -> a.at().compareTo(b.at()));
  }

  @Test
  void cashNeverRunsOutEvenWhenEveryTradeLoses() {
    List<Candidate> markets = LongStream.range(1, 30).mapToObj(DemoScriptTest::finished).toList();
    List<Candidate> open =
        LongStream.range(50, 60)
            .mapToObj(id -> new Candidate(id, null, null, history(25, "0.40", "0.01")))
            .toList();
    DemoScript script = DemoScript.write(markets, open, NOW);
    BigDecimal spent =
        script.steps().stream()
            .filter(s -> s.action() == Action.BUY)
            .map(s -> s.credits().negate())
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    assertThat(spent).isLessThan(new BigDecimal("10000"));
    assertThat(script.values().getFirst().value()).isEqualByComparingTo("10000");
    assertThat(script.values()).allMatch(v -> v.value().signum() > 0 && !v.at().isAfter(NOW));
  }

  @Test
  void skipsMarketsThatNeverHadATradablePrice() {
    Candidate flat =
        new Candidate(1, BigDecimal.ONE, NOW.minus(Duration.ofDays(1)), history(20, "0.99", "0"));
    Candidate empty = new Candidate(2, BigDecimal.ONE, NOW.minus(Duration.ofDays(1)), List.of());
    assertThat(DemoScript.write(List.of(flat, empty), List.of(empty), NOW).steps()).isEmpty();
  }
}
