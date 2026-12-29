package com.papermarkets.demo;

import com.papermarkets.account.LedgerService;
import com.papermarkets.account.Money;
import com.papermarkets.market.Outcome;
import com.papermarkets.market.PricePoint;
import com.papermarkets.portfolio.dto.AccountValue;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The past of a demo account. Markets, prices and results are real. Which trades were "made" is
 * chosen here, with the results known, so that every page has something to show.
 */
record DemoScript(Instant startedAt, List<Step> steps, List<AccountValue> values) {

  enum Action {
    BUY,
    SELL,
    PAYOUT
  }

  record Step(
      Instant at,
      Action action,
      long marketId,
      Outcome outcome,
      BigDecimal quantity,
      BigDecimal price) {

    /** What it adds to the cash. */
    BigDecimal credits() {
      return action == Action.BUY
          ? Money.cost(price, quantity).negate()
          : Money.proceeds(price, quantity);
    }
  }

  /** A market and its Yes prices, oldest first. The payout is null while it is undecided. */
  record Candidate(
      long marketId, BigDecimal yesPayout, Instant resolvedAt, List<PricePoint> history) {}

  static final int FINISHED = 16;
  static final int OPEN = 4;

  private static final int VALUES = 120;
  private static final Duration LENGTH = Duration.ofDays(27);

  private record Plan(boolean won, BigDecimal price) {}

  private static Plan won(String price) {
    return new Plan(true, new BigDecimal(price));
  }

  private static Plan lost(String price) {
    return new Plan(false, new BigDecimal(price));
  }

  /** Entry prices to look for. Favourites win more often than outsiders, as in real life. */
  private static final List<Plan> PLAN =
      List.of(
          won("0.65"),
          won("0.45"),
          lost("0.25"),
          won("0.75"),
          won("0.52"),
          won("0.85"),
          won("0.55"),
          lost("0.35"),
          won("0.35"),
          lost("0.65"),
          won("0.70"),
          lost("0.15"),
          won("0.60"),
          won("0.48"),
          won("0.80"),
          lost("0.20"));

  static DemoScript write(List<Candidate> finished, List<Candidate> open, Instant now) {
    Instant earliest = now.minus(LENGTH);
    List<Step> steps = new ArrayList<>();
    Map<Long, Candidate> used = new HashMap<>();
    for (Candidate market : finished) {
      if (used.size() == FINISHED) {
        break;
      }
      Plan plan = PLAN.get(used.size());
      boolean yes = (market.yesPayout().signum() > 0) == plan.won();
      List<Step> played = playFinished(market, yes, plan.price(), used.size(), earliest);
      if (!played.isEmpty()) {
        steps.addAll(played);
        used.put(market.marketId(), market);
      }
    }
    int bought = 0;
    for (Candidate market : open) {
      if (bought == OPEN) {
        break;
      }
      Outcome outcome = bought % 2 == 0 ? Outcome.YES : Outcome.NO;
      List<PricePoint> choices =
          tradable(
              market,
              outcome,
              p ->
                  p.at().isAfter(now.minus(Duration.ofDays(12)))
                      && p.at().isBefore(now.minus(Duration.ofDays(1))));
      if (!choices.isEmpty()) {
        steps.add(buy(market, outcome, choices.get(choices.size() / 2), 350));
        used.put(market.marketId(), market);
        bought++;
      }
    }
    steps.sort(Comparator.comparing(Step::at));
    Instant start = steps.isEmpty() ? now : steps.getFirst().at().minus(Duration.ofHours(12));
    return new DemoScript(start, List.copyOf(steps), values(steps, used, start, now));
  }

  private static List<Step> playFinished(
      Candidate market, boolean yes, BigDecimal wanted, int index, Instant earliest) {
    Outcome outcome = yes ? Outcome.YES : Outcome.NO;
    Instant latest = market.resolvedAt().minus(Duration.ofHours(12));
    List<PricePoint> choices =
        tradable(market, outcome, p -> p.at().isAfter(earliest) && p.at().isBefore(latest));
    PricePoint entry =
        choices.stream()
            .min(Comparator.comparing(p -> own(outcome, p.price()).subtract(wanted).abs()))
            .orElse(null);
    if (entry == null) {
      return List.of();
    }
    List<Step> steps = new ArrayList<>();
    // At most 20 stakes of 350, so the starting credits always cover them.
    Step buy = buy(market, outcome, entry, 200 + 50 * (index % 4));
    steps.add(buy);
    BigDecimal left = buy.quantity();
    List<PricePoint> later = choices.stream().filter(p -> p.at().isAfter(entry.at())).toList();
    if (index % 3 == 0 && !later.isEmpty()) {
      PricePoint exit = later.get(later.size() / 2);
      BigDecimal sold = left.divide(BigDecimal.TWO, 0, RoundingMode.DOWN);
      steps.add(
          new Step(
              exit.at(),
              Action.SELL,
              market.marketId(),
              outcome,
              sold,
              own(outcome, exit.price())));
      left = left.subtract(sold);
    }
    steps.add(
        new Step(
            market.resolvedAt(),
            Action.PAYOUT,
            market.marketId(),
            outcome,
            left,
            own(outcome, market.yesPayout())));
    return steps;
  }

  private static Step buy(Candidate market, Outcome outcome, PricePoint entry, int stake) {
    BigDecimal price = own(outcome, entry.price());
    BigDecimal quantity = BigDecimal.valueOf(stake).divide(price, 0, RoundingMode.DOWN);
    return new Step(entry.at(), Action.BUY, market.marketId(), outcome, quantity, price);
  }

  private static List<PricePoint> tradable(
      Candidate market, Outcome outcome, Predicate<PricePoint> when) {
    BigDecimal low = new BigDecimal("0.1");
    BigDecimal high = new BigDecimal("0.9");
    return market.history().stream()
        .filter(when)
        .filter(p -> own(outcome, p.price()).compareTo(low) >= 0)
        .filter(p -> own(outcome, p.price()).compareTo(high) <= 0)
        .toList();
  }

  private static BigDecimal own(Outcome outcome, BigDecimal yesPrice) {
    BigDecimal price = outcome == Outcome.YES ? yesPrice : BigDecimal.ONE.subtract(yesPrice);
    return price.setScale(6, RoundingMode.HALF_UP);
  }

  /** Cash plus the shares at the price of that time, at evenly spaced moments. */
  private static List<AccountValue> values(
      List<Step> steps, Map<Long, Candidate> markets, Instant start, Instant now) {
    record Lot(long marketId, Outcome outcome) {}
    List<AccountValue> values = new ArrayList<>();
    Map<Lot, BigDecimal> held = new HashMap<>();
    BigDecimal cash = LedgerService.STARTING_CREDITS;
    int next = 0;
    Duration gap = Duration.between(start, now).dividedBy(VALUES);
    for (int i = 0; i < VALUES && !steps.isEmpty(); i++) {
      Instant at = start.plus(gap.multipliedBy(i));
      for (; next < steps.size() && !steps.get(next).at().isAfter(at); next++) {
        Step step = steps.get(next);
        cash = cash.add(step.credits());
        held.merge(
            new Lot(step.marketId(), step.outcome()),
            step.action() == Action.BUY ? step.quantity() : step.quantity().negate(),
            BigDecimal::add);
      }
      BigDecimal value = cash;
      for (Map.Entry<Lot, BigDecimal> lot : held.entrySet()) {
        BigDecimal price = priceAt(markets.get(lot.getKey().marketId()).history(), at);
        value = value.add(Money.proceeds(own(lot.getKey().outcome(), price), lot.getValue()));
      }
      values.add(new AccountValue(at, value));
    }
    return List.copyOf(values);
  }

  private static BigDecimal priceAt(List<PricePoint> history, Instant at) {
    BigDecimal price = history.getFirst().price();
    for (PricePoint point : history) {
      if (point.at().isAfter(at)) {
        break;
      }
      price = point.price();
    }
    return price;
  }
}
