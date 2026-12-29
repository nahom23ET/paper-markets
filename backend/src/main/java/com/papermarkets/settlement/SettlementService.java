package com.papermarkets.settlement;

import com.papermarkets.account.Account;
import com.papermarkets.account.AccountKind;
import com.papermarkets.account.LedgerService;
import com.papermarkets.account.LedgerType;
import com.papermarkets.account.Money;
import com.papermarkets.common.TransactionRunner;
import com.papermarkets.market.Market;
import com.papermarkets.market.MarketLock;
import com.papermarkets.market.MarketRepository;
import com.papermarkets.market.MarketStatus;
import com.papermarkets.market.MarketSyncService;
import com.papermarkets.market.Outcome;
import com.papermarkets.market.adapter.ProviderUnavailableException;
import com.papermarkets.trading.Position;
import com.papermarkets.trading.PositionRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Pays out positions with the result from the exchange. Safe to run at any time, any number of
 * times and on several servers: a paid position is empty, so there is nothing left to pay.
 */
@Service
public class SettlementService {

  private static final Logger log = LoggerFactory.getLogger(SettlementService.class);

  private final MarketRepository markets;
  private final MarketSyncService sync;
  private final MarketLock marketLock;
  private final PositionRepository positions;
  private final PayoutRepository payouts;
  private final LedgerService ledger;
  private final TransactionRunner transactions;
  private final Clock clock;

  SettlementService(
      MarketRepository markets,
      MarketSyncService sync,
      MarketLock marketLock,
      PositionRepository positions,
      PayoutRepository payouts,
      LedgerService ledger,
      TransactionRunner transactions,
      Clock clock) {
    this.markets = markets;
    this.sync = sync;
    this.marketLock = marketLock;
    this.positions = positions;
    this.payouts = payouts;
    this.ledger = ledger;
    this.transactions = transactions;
    this.clock = clock;
  }

  /** Asks the exchanges about every market somebody holds, then pays out the resolved ones. */
  public void run() {
    refreshHeldMarkets();
    for (long marketId : positions.findMarketsToSettle()) {
      try {
        int paid = transactions.run(() -> settle(marketId));
        log.info("Settled market {}: {} positions paid", marketId, paid);
      } catch (RuntimeException e) {
        // One broken market must not hold up the others. The next run tries it again.
        log.error("Settling market {} failed", marketId, e);
      }
    }
  }

  private void refreshHeldMarkets() {
    markets.findHeld().stream()
        .collect(Collectors.groupingBy(Market::getSource))
        .forEach((source, held) -> {
          try {
            sync.refresh(held);
          } catch (ProviderUnavailableException e) {
            log.warn("No results from {} right now, trying again later", source);
          }
        });
  }

  /** The market lock waits for running trades and keeps new ones out until everyone is paid. */
  private int settle(long marketId) {
    if (marketLock.exclusive(marketId).orElseThrow() != MarketStatus.RESOLVED) {
      return 0;
    }
    BigDecimal yesPayout = markets.findById(marketId).orElseThrow().getYesPayout();
    List<Position> open = positions.findOpen(marketId);
    Map<Long, Account> accounts =
        ledger.lockAll(
            open.stream().map(Position::getUserId).distinct().toList(), AccountKind.MAIN);
    for (Position position : open) {
      BigDecimal price =
          position.getOutcome() == Outcome.YES ? yesPayout : BigDecimal.ONE.subtract(yesPayout);
      BigDecimal amount = Money.proceeds(price, position.getQuantity());
      payouts.save(Payout.settle(position, price, amount, clock.instant()));
      ledger.post(
          accounts.get(position.getUserId()),
          LedgerType.SETTLEMENT,
          amount,
          "market:" + marketId + ":" + position.getOutcome());
    }
    return open.size();
  }
}
