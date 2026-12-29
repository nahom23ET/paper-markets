package com.papermarkets.practice;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Its row lock guards the whole market: the book, the fills, the positions and the pairs. */
@Entity
@Table(name = "practice_markets")
class PracticeMarket {

  enum Status {
    OPEN,
    SETTLED
  }

  @Id private Long id;

  private Long marketId;

  @Enumerated(EnumType.STRING)
  private Status status;

  private long openPairs;

  protected PracticeMarket() {}

  void mint(long pairs) {
    openPairs += pairs;
  }

  void burn(long pairs) {
    if (pairs > openPairs) {
      throw new IllegalStateException("Market " + id + " would burn more pairs than exist");
    }
    openPairs -= pairs;
  }

  void settle() {
    status = Status.SETTLED;
    openPairs = 0;
  }

  boolean isOpen() {
    return status == Status.OPEN;
  }

  Long getId() {
    return id;
  }

  Long getMarketId() {
    return marketId;
  }

  long getOpenPairs() {
    return openPairs;
  }
}
