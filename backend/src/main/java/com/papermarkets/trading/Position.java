package com.papermarkets.trading;

import com.papermarkets.account.Money;
import com.papermarkets.common.ApiException;
import com.papermarkets.market.Outcome;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Shares of one outcome held by one user. Change it only while holding the account's row lock. */
@Entity
@Table(name = "positions")
public class Position {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private Long userId;
  private Long marketId;

  @Enumerated(EnumType.STRING)
  private Outcome outcome;

  private BigDecimal quantity = BigDecimal.ZERO;
  private BigDecimal cost = BigDecimal.ZERO;
  private BigDecimal realizedPnl = BigDecimal.ZERO;

  protected Position() {}

  public Position(long userId, long marketId, Outcome outcome) {
    this.userId = userId;
    this.marketId = marketId;
    this.outcome = outcome;
  }

  public void add(BigDecimal shares, BigDecimal paid) {
    quantity = quantity.add(shares);
    cost = cost.add(paid);
  }

  /**
   * Removes shares at their average cost.
   *
   * @return the profit or loss made on them
   */
  public BigDecimal remove(BigDecimal shares, BigDecimal received) {
    int left = quantity.compareTo(shares);
    if (left < 0) {
      throw ApiException.conflict(
          "INSUFFICIENT_SHARES", "You do not have that many shares to sell.");
    }
    // Selling everything takes the whole cost, so no rounding remainder is left behind.
    BigDecimal costOfShares =
        left == 0
            ? cost
            : cost.multiply(shares).divide(quantity, Money.SCALE, RoundingMode.HALF_UP);
    BigDecimal profit = received.subtract(costOfShares);
    quantity = quantity.subtract(shares);
    cost = cost.subtract(costOfShares);
    realizedPnl = realizedPnl.add(profit);
    return profit;
  }

  public Long getUserId() {
    return userId;
  }

  public Long getMarketId() {
    return marketId;
  }

  public Outcome getOutcome() {
    return outcome;
  }

  public BigDecimal getQuantity() {
    return quantity;
  }

  public BigDecimal getCost() {
    return cost;
  }

  public BigDecimal getRealizedPnl() {
    return realizedPnl;
  }
}
