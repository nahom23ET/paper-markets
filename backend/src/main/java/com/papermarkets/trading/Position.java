package com.papermarkets.trading;

import com.papermarkets.market.Outcome;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Shares of one outcome held by one user. Change it only while holding the account's row lock. */
@Entity
@Table(name = "positions")
public class Position extends Holding {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private Long userId;
  private Long marketId;

  @Enumerated(EnumType.STRING)
  private Outcome outcome;

  protected Position() {}

  public Position(long userId, long marketId, Outcome outcome) {
    this.userId = userId;
    this.marketId = marketId;
    this.outcome = outcome;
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
}
