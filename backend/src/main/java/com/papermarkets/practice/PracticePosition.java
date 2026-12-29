package com.papermarkets.practice;

import com.papermarkets.common.ApiException;
import com.papermarkets.market.Outcome;
import com.papermarkets.trading.Holding;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "practice_positions")
class PracticePosition extends Holding {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private Long userId;
  private Long practiceMarketId;

  @Enumerated(EnumType.STRING)
  private Outcome outcome;

  private BigDecimal reserved = BigDecimal.ZERO;

  protected PracticePosition() {}

  PracticePosition(long userId, long practiceMarketId, Outcome outcome) {
    this.userId = userId;
    this.practiceMarketId = practiceMarketId;
    this.outcome = outcome;
  }

  /** Promises shares to a sell order, so they cannot be sold twice. */
  void reserve(long shares) {
    BigDecimal next = reserved.add(BigDecimal.valueOf(shares));
    if (next.compareTo(getQuantity()) > 0) {
      throw ApiException.conflict(
          "INSUFFICIENT_SHARES", "You do not have that many free shares to sell.");
    }
    reserved = next;
  }

  void release(long shares) {
    reserved = reserved.subtract(BigDecimal.valueOf(shares));
  }

  Long getUserId() {
    return userId;
  }

  Outcome getOutcome() {
    return outcome;
  }

  BigDecimal getReserved() {
    return reserved;
  }
}
