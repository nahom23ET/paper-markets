package com.papermarkets.settlement;

import com.papermarkets.market.Outcome;
import com.papermarkets.trading.Position;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "payouts")
class Payout {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private Long userId;
  private Long marketId;

  @Enumerated(EnumType.STRING)
  private Outcome outcome;

  private BigDecimal quantity;
  private BigDecimal cost;
  private BigDecimal payoutPrice;
  private BigDecimal amount;
  private BigDecimal realizedPnl;
  private Instant createdAt;

  protected Payout() {}

  /** Empties the position and records what it was worth in the end. */
  static Payout settle(Position position, BigDecimal price, BigDecimal amount, Instant now) {
    Payout payout = new Payout();
    payout.userId = position.getUserId();
    payout.marketId = position.getMarketId();
    payout.outcome = position.getOutcome();
    payout.quantity = position.getQuantity();
    payout.cost = position.getCost();
    payout.payoutPrice = price;
    payout.amount = amount;
    payout.realizedPnl = position.remove(position.getQuantity(), amount);
    payout.createdAt = now;
    return payout;
  }
}
