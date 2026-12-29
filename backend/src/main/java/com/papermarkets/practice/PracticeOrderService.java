package com.papermarkets.practice;

import com.papermarkets.account.Account;
import com.papermarkets.account.AccountKind;
import com.papermarkets.account.LedgerService;
import com.papermarkets.account.LedgerType;
import com.papermarkets.account.Money;
import com.papermarkets.common.ApiException;
import com.papermarkets.common.TransactionRunner;
import com.papermarkets.market.MarketQueryService;
import com.papermarkets.market.Outcome;
import com.papermarkets.practice.OrderMatcher.Incoming;
import com.papermarkets.practice.OrderMatcher.Match;
import com.papermarkets.practice.OrderMatcher.Resting;
import com.papermarkets.practice.PracticeOrder.CancelReason;
import com.papermarkets.practice.PracticeOrder.Status;
import com.papermarkets.practice.dto.PlaceOrderRequest;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Places, matches, cancels and settles practice orders. Everything about one market happens under
 * its row lock, one order at a time, which is what makes price-time priority exact.
 */
@Service
public class PracticeOrderService {

  private static final int MAX_OPEN_ORDERS = 100;

  public record Placed(PracticeOrder order, boolean replayed) {}

  private final PracticeMarketRepository practiceMarkets;
  private final PracticeOrderRepository orders;
  private final PracticeFillRepository fills;
  private final PracticePositionRepository positions;
  private final MarketQueryService markets;
  private final LedgerService ledger;
  private final TransactionRunner transactions;
  private final Clock clock;

  PracticeOrderService(
      PracticeMarketRepository practiceMarkets,
      PracticeOrderRepository orders,
      PracticeFillRepository fills,
      PracticePositionRepository positions,
      MarketQueryService markets,
      LedgerService ledger,
      TransactionRunner transactions,
      Clock clock) {
    this.practiceMarkets = practiceMarkets;
    this.orders = orders;
    this.fills = fills;
    this.positions = positions;
    this.markets = markets;
    this.ledger = ledger;
    this.transactions = transactions;
    this.clock = clock;
  }

  public Placed place(long userId, String idempotencyKey, PlaceOrderRequest request) {
    return transactions.run(() -> placeLocked(userId, idempotencyKey, request));
  }

  private Placed placeLocked(long userId, String key, PlaceOrderRequest request) {
    PracticeMarket market = lockMarket(request.practiceMarketId());
    BookSide side = BookSide.of(request.outcome(), request.side());
    BigDecimal yesPrice = BookSide.yesPrice(request.outcome(), request.price());
    List<PracticeOrder> opposite =
        side == BookSide.BID
            ? orders.findAsksFor(market.getId(), yesPrice, request.quantity())
            : orders.findBidsFor(market.getId(), yesPrice, request.quantity());
    Map<Long, Account> accounts =
        lockAccounts(
            Stream.concat(Stream.of(userId), opposite.stream().map(PracticeOrder::getUserId)));

    // Only now: the account lock also covers the same key being used in another market.
    Optional<PracticeOrder> earlier = orders.findByUserIdAndIdempotencyKey(userId, key);
    if (earlier.isPresent()) {
      if (!earlier.get().answers(request)) {
        throw new ApiException(
            HttpStatus.UNPROCESSABLE_CONTENT,
            "IDEMPOTENCY_KEY_REUSED",
            "This idempotency key was already used for a different order.");
      }
      return new Placed(earlier.get(), true);
    }
    requireOpen(market);
    if (orders.countByUserIdAndStatus(userId, Status.OPEN) >= MAX_OPEN_ORDERS) {
      throw ApiException.conflict(
          "TOO_MANY_ORDERS",
          "Cancel some open orders first. The limit is " + MAX_OPEN_ORDERS + ".");
    }

    PracticeOrder order = new PracticeOrder(userId, key, request, clock.instant());
    reserve(order, accounts.get(userId));
    orders.save(order);

    Map<Long, PracticeOrder> resting =
        opposite.stream().collect(Collectors.toMap(PracticeOrder::getId, Function.identity()));
    OrderMatcher.Result result =
        OrderMatcher.match(
            new Incoming(userId, side, yesPrice, request.quantity()),
            opposite.stream()
                .map(o -> new Resting(o.getId(), o.getUserId(), o.getYesPrice(), o.getRemaining()))
                .toList());
    for (Match match : result.matches()) {
      execute(market, resting.get(match.restingOrderId()), order, match, accounts);
    }
    if (result.stoppedAtOwnOrder()) {
      cancel(order, accounts.get(userId), CancelReason.SELF_TRADE);
    }
    return new Placed(order, false);
  }

  private void execute(
      PracticeMarket market,
      PracticeOrder maker,
      PracticeOrder taker,
      Match match,
      Map<Long, Account> accounts) {
    long quantity = match.quantity();
    PracticeFill fill =
        fills.save(new PracticeFill(maker, taker, match.yesPrice(), quantity, clock.instant()));
    switch (fill.getKind()) {
      case MINT -> market.mint(quantity);
      case BURN -> market.burn(quantity);
      case TRANSFER -> {}
    }
    for (PracticeOrder order : List.of(maker, taker)) {
      apply(order, match, accounts.get(order.getUserId()), "practice-fill:" + fill.getId());
    }
  }

  /** Moves one side of a fill: credits against shares. */
  private void apply(PracticeOrder order, Match match, Account account, String reference) {
    long quantity = match.quantity();
    BigDecimal shares = BigDecimal.valueOf(quantity);
    // A whole number of shares at a price with 2 decimals never needs rounding.
    BigDecimal amount = order.ownPrice(match.yesPrice()).multiply(shares).setScale(Money.SCALE);
    PracticePosition position = position(order);
    if (order.isBuy()) {
      // The reservation was made at the limit price. A better fill gives the difference back.
      ledger.release(account, reservation(order, quantity));
      ledger.post(account, LedgerType.BUY, amount.negate(), reference);
      position.add(shares, amount);
    } else {
      position.release(quantity);
      position.remove(shares, amount);
      ledger.post(account, LedgerType.SELL, amount, reference);
    }
    positions.save(position);
    order.fill(quantity);
  }

  /** Cancels an order of this user. Somebody else's order looks like it does not exist. */
  public PracticeOrder cancel(long userId, long orderId) {
    return transactions.run(() -> {
      long marketId =
          orders
              .findMarketOf(orderId, userId)
              .orElseThrow(() -> ApiException.notFound("This order"));
      lockMarket(marketId);
      Account account = ledger.lock(userId, AccountKind.PRACTICE);
      // Read after locking, because it may just have been filled.
      PracticeOrder order = orders.findById(orderId).orElseThrow();
      if (order.getStatus() == Status.FILLED) {
        throw ApiException.conflict("ORDER_FILLED", "This order was already filled.");
      }
      if (order.isOpen()) {
        cancel(order, account, CancelReason.BY_USER);
      }
      return order;
    });
  }

  private void cancel(PracticeOrder order, Account account, CancelReason reason) {
    if (order.isBuy()) {
      ledger.release(account, reservation(order, order.getRemaining()));
    } else {
      position(order).release(order.getRemaining());
    }
    order.cancel(reason);
  }

  /** Cancels what is open and pays every pair its 1 credit. Running it again does nothing. */
  void settle(long practiceMarketId) {
    transactions.run(() -> {
      PracticeMarket market = lockMarket(practiceMarketId);
      BigDecimal yesPayout = markets.require(market.getMarketId()).getYesPayout();
      if (!market.isOpen() || yesPayout == null) {
        return null;
      }
      List<PracticeOrder> open =
          orders.findByPracticeMarketIdAndStatus(practiceMarketId, Status.OPEN);
      List<PracticePosition> held =
          positions.findByPracticeMarketIdAndQuantityGreaterThan(practiceMarketId, BigDecimal.ZERO);
      Map<Long, Account> accounts =
          lockAccounts(
              Stream.concat(
                  open.stream().map(PracticeOrder::getUserId),
                  held.stream().map(PracticePosition::getUserId)));
      open.forEach(o -> cancel(o, accounts.get(o.getUserId()), CancelReason.MARKET_SETTLED));
      for (PracticePosition position : held) {
        BigDecimal amount =
            Money.proceeds(
                BookSide.yesPrice(position.getOutcome(), yesPayout), position.getQuantity());
        position.remove(position.getQuantity(), amount);
        ledger.post(
            accounts.get(position.getUserId()),
            LedgerType.SETTLEMENT,
            amount,
            "practice-market:" + practiceMarketId + ":" + position.getOutcome());
      }
      market.settle();
      return null;
    });
  }

  private void reserve(PracticeOrder order, Account account) {
    if (order.isBuy()) {
      ledger.reserve(account, reservation(order, order.getQuantity()));
    } else {
      position(order).reserve(order.getQuantity());
    }
  }

  private static BigDecimal reservation(PracticeOrder order, long shares) {
    return order.getPrice().multiply(BigDecimal.valueOf(shares)).setScale(Money.SCALE);
  }

  private PracticePosition position(PracticeOrder order) {
    long userId = order.getUserId();
    long marketId = order.getPracticeMarketId();
    Outcome outcome = order.getOutcome();
    return positions
        .findByUserIdAndPracticeMarketIdAndOutcome(userId, marketId, outcome)
        .orElseGet(() -> new PracticePosition(userId, marketId, outcome));
  }

  private PracticeMarket lockMarket(long id) {
    return practiceMarkets.lock(id).orElseThrow(() -> ApiException.notFound("This market"));
  }

  private Map<Long, Account> lockAccounts(Stream<Long> userIds) {
    Set<Long> ids = userIds.collect(Collectors.toSet());
    return ids.isEmpty() ? Map.of() : ledger.lockAll(ids, AccountKind.PRACTICE);
  }

  private void requireOpen(PracticeMarket market) {
    // The real market closing means the result may be known, so practice trading stops as well.
    if (!market.isOpen() || !markets.require(market.getMarketId()).isOpen()) {
      throw ApiException.conflict("MARKET_CLOSED", "This market is not open for trading.");
    }
  }
}
