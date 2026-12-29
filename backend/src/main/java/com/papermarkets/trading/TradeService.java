package com.papermarkets.trading;

import com.papermarkets.account.Account;
import com.papermarkets.account.AccountKind;
import com.papermarkets.account.LedgerService;
import com.papermarkets.account.LedgerType;
import com.papermarkets.account.Money;
import com.papermarkets.common.ApiException;
import com.papermarkets.common.TransactionRunner;
import com.papermarkets.market.Market;
import com.papermarkets.market.MarketLock;
import com.papermarkets.market.MarketQueryService;
import com.papermarkets.market.MarketStatus;
import com.papermarkets.market.MarketSyncService;
import com.papermarkets.market.OrderBook;
import com.papermarkets.market.QuoteService;
import com.papermarkets.market.Side;
import com.papermarkets.market.adapter.ProviderUnavailableException;
import com.papermarkets.trading.dto.TradeRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Fills a trade against the real order book. It fills at the best price only, up to the size shown
 * there, and drops the rest, like an immediate-or-cancel order.
 */
@Service
public class TradeService {

  private static final Logger log = LoggerFactory.getLogger(TradeService.class);

  /** A paused or closed market must be noticed before trading, so its status may not be older. */
  private static final Duration STATUS_MAX_AGE = Duration.ofSeconds(60);

  /**
   * Paper trades never reach the exchange, so a level still looks full after we "took" it. For this
   * long, what a user took is subtracted from the size shown.
   */
  private static final Duration LEVEL_MEMORY = Duration.ofMinutes(10);

  public record Result(Trade trade, boolean replayed) {}

  private final TradeRepository trades;
  private final PositionRepository positions;
  private final LedgerService ledger;
  private final MarketQueryService markets;
  private final MarketSyncService sync;
  private final MarketLock marketLock;
  private final QuoteService quotes;
  private final TransactionRunner transactions;
  private final Clock clock;

  TradeService(
      TradeRepository trades,
      PositionRepository positions,
      LedgerService ledger,
      MarketQueryService markets,
      MarketSyncService sync,
      MarketLock marketLock,
      QuoteService quotes,
      TransactionRunner transactions,
      Clock clock) {
    this.trades = trades;
    this.positions = positions;
    this.ledger = ledger;
    this.markets = markets;
    this.sync = sync;
    this.marketLock = marketLock;
    this.quotes = quotes;
    this.transactions = transactions;
    this.clock = clock;
  }

  public Result trade(long userId, String idempotencyKey, TradeRequest request) {
    // A retry must get its first answer even if the market has moved or closed since.
    Optional<Result> earlier = replay(userId, idempotencyKey, request);
    if (earlier.isPresent()) {
      return earlier.get();
    }
    // Network calls happen here, before the transaction, so no lock is held while waiting.
    Market market = currentMarket(request.marketId());
    requireOpen(market.getStatus());
    OrderBook book = quotes.book(market).orElseThrow(TradeService::staleQuote);
    Result result = transactions.run(() -> fill(userId, idempotencyKey, request, book));
    log.atInfo()
        .addKeyValue("tradeId", result.trade().getId())
        .addKeyValue("userId", userId)
        .addKeyValue("marketId", request.marketId())
        .addKeyValue("replayed", result.replayed())
        .log("trade filled");
    return result;
  }

  private Result fill(long userId, String key, TradeRequest request, OrderBook book) {
    requireOpen(marketLock.shared(request.marketId()).orElseThrow());
    Account account = ledger.lock(userId, AccountKind.MAIN);
    // Checked again under the lock: the same request may have been running twice.
    Optional<Result> earlier = replay(userId, key, request);
    if (earlier.isPresent()) {
      return earlier.get();
    }
    if (quotes.isStale(book)) {
      throw staleQuote();
    }
    OrderBook.Level level =
        book.bestFor(request.outcome(), request.side()).orElseThrow(TradeService::noLiquidity);
    requireWithinLimit(request, level.price());
    BigDecimal quantity = request.quantity().min(availableSize(userId, request, level));
    if (quantity.signum() <= 0) {
      throw noLiquidity();
    }

    Position position =
        positions
            .findByUserIdAndMarketIdAndOutcome(userId, request.marketId(), request.outcome())
            .orElseGet(() -> new Position(userId, request.marketId(), request.outcome()));
    boolean buying = request.side() == Side.BUY;
    BigDecimal amount;
    BigDecimal profit = null;
    if (buying) {
      amount = Money.cost(level.price(), quantity);
      position.add(quantity, amount);
    } else {
      if (position.getQuantity().compareTo(request.quantity()) < 0) {
        throw ApiException.conflict(
            "INSUFFICIENT_SHARES", "You do not have that many shares to sell.");
      }
      amount = Money.proceeds(level.price(), quantity);
      profit = position.remove(quantity, amount);
    }
    positions.save(position);
    Trade trade =
        trades.save(
            new Trade(
                userId, key, request, quantity, level.price(), amount, profit, clock.instant()));
    ledger.post(
        account,
        buying ? LedgerType.BUY : LedgerType.SELL,
        buying ? amount.negate() : amount,
        "trade:" + trade.getId());
    return new Result(trade, false);
  }

  private Optional<Result> replay(long userId, String key, TradeRequest request) {
    Optional<Trade> earlier = trades.findByUserIdAndIdempotencyKey(userId, key);
    if (earlier.isPresent() && !earlier.get().answers(request)) {
      throw new ApiException(
          HttpStatus.UNPROCESSABLE_CONTENT,
          "IDEMPOTENCY_KEY_REUSED",
          "This idempotency key was already used for a different trade.");
    }
    return earlier.map(trade -> new Result(trade, true));
  }

  private Market currentMarket(long marketId) {
    Market market = markets.require(marketId);
    // The distance in both directions: a time in the future is not proof of a fresh status.
    Duration age = Duration.between(market.getSyncedAt(), clock.instant()).abs();
    boolean old = age.compareTo(STATUS_MAX_AGE) > 0;
    if (!old || market.getStatus() != MarketStatus.OPEN) {
      return market;
    }
    try {
      sync.refresh(List.of(market));
    } catch (ProviderUnavailableException e) {
      throw staleQuote();
    }
    return markets.require(marketId);
  }

  private BigDecimal availableSize(long userId, TradeRequest request, OrderBook.Level level) {
    Instant since = clock.instant().minus(LEVEL_MEMORY);
    BigDecimal taken =
        trades.takenFromLevel(
            userId,
            request.marketId(),
            request.outcome(),
            request.side(),
            level.price(),
            BigDecimal.ONE.subtract(level.price()),
            since);
    return level.size().subtract(taken).setScale(2, RoundingMode.DOWN);
  }

  private static void requireOpen(MarketStatus status) {
    if (status != MarketStatus.OPEN) {
      throw ApiException.conflict("MARKET_CLOSED", "This market is not open for trading.");
    }
  }

  private static void requireWithinLimit(TradeRequest request, BigDecimal price) {
    int comparison = price.compareTo(request.limitPrice());
    boolean worse = request.side() == Side.BUY ? comparison > 0 : comparison < 0;
    if (worse) {
      throw ApiException.conflict(
          "PRICE_MOVED",
          "The price moved to "
              + price.stripTrailingZeros().toPlainString()
              + " before your trade arrived. Check it and try again.");
    }
  }

  private static ApiException staleQuote() {
    return ApiException.unavailable(
        "STALE_QUOTE", "The exchange has no fresh price right now, so nothing was traded.");
  }

  private static ApiException noLiquidity() {
    return ApiException.conflict(
        "NO_LIQUIDITY", "Nothing is left at the best price right now. Try again later.");
  }
}
