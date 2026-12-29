package com.papermarkets.practice;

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
@Table(name = "practice_fills")
class PracticeFill {

  /** What a trade does to the number of Yes and No pairs. */
  enum Kind {
    /** One user sells shares to another. */
    TRANSFER,
    /** A Yes buyer and a No buyer pay 1 credit together, and a new pair is made. */
    MINT,
    /** A Yes seller and a No seller give a pair back and share its 1 credit. */
    BURN;

    static Kind of(PracticeOrder a, PracticeOrder b) {
      if (a.getSide() != b.getSide()) {
        return TRANSFER;
      }
      return a.isBuy() ? MINT : BURN;
    }
  }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private Long practiceMarketId;
  private Long makerOrderId;
  private Long takerOrderId;

  @Enumerated(EnumType.STRING)
  private Kind kind;

  private BigDecimal yesPrice;
  private long quantity;
  private Instant createdAt;

  protected PracticeFill() {}

  PracticeFill(
      PracticeOrder maker, PracticeOrder taker, BigDecimal yesPrice, long quantity, Instant now) {
    this.practiceMarketId = taker.getPracticeMarketId();
    this.makerOrderId = maker.getId();
    this.takerOrderId = taker.getId();
    this.kind = Kind.of(maker, taker);
    this.yesPrice = yesPrice;
    this.quantity = quantity;
    this.createdAt = now;
  }

  Long getId() {
    return id;
  }

  Kind getKind() {
    return kind;
  }
}
