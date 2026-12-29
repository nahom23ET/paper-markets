package com.papermarkets.practice;

import com.papermarkets.market.Outcome;
import com.papermarkets.market.Side;
import com.papermarkets.practice.dto.PlaceOrderRequest;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

/** A limit order. The id is handed out under the market lock, so it also is the time priority. */
@Entity
@Table(name = "practice_orders")
public class PracticeOrder {

  public enum Status {
    OPEN,
    FILLED,
    CANCELLED
  }

  public enum CancelReason {
    BY_USER,
    SELF_TRADE,
    MARKET_SETTLED
  }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private Long practiceMarketId;
  private Long userId;

  @Enumerated(EnumType.STRING)
  private Outcome outcome;

  @Enumerated(EnumType.STRING)
  private Side side;

  private BigDecimal price;
  private long quantity;
  private long remaining;

  @Enumerated(EnumType.STRING)
  private Status status;

  @Enumerated(EnumType.STRING)
  private CancelReason cancelReason;

  @Enumerated(EnumType.STRING)
  private BookSide bookSide;

  private BigDecimal yesPrice;
  private String idempotencyKey;
  private Instant createdAt;

  protected PracticeOrder() {}

  PracticeOrder(long userId, String idempotencyKey, PlaceOrderRequest request, Instant now) {
    this.userId = userId;
    this.idempotencyKey = idempotencyKey;
    this.practiceMarketId = request.practiceMarketId();
    this.outcome = request.outcome();
    this.side = request.side();
    this.price = request.price();
    this.quantity = request.quantity();
    this.remaining = request.quantity();
    this.status = Status.OPEN;
    this.bookSide = BookSide.of(outcome, side);
    this.yesPrice = BookSide.yesPrice(outcome, price);
    this.createdAt = now;
  }

  boolean answers(PlaceOrderRequest request) {
    return practiceMarketId.equals(request.practiceMarketId())
        && outcome == request.outcome()
        && side == request.side()
        && price.compareTo(request.price()) == 0
        && quantity == request.quantity();
  }

  void fill(long shares) {
    if (status != Status.OPEN || shares > remaining) {
      throw new IllegalStateException("Order " + id + " cannot be filled with " + shares);
    }
    remaining -= shares;
    if (remaining == 0) {
      status = Status.FILLED;
    }
  }

  void cancel(CancelReason reason) {
    status = Status.CANCELLED;
    cancelReason = reason;
  }

  boolean isBuy() {
    return side == Side.BUY;
  }

  boolean isOpen() {
    return status == Status.OPEN;
  }

  /** What this order's own outcome costs when Yes trades at this price. */
  BigDecimal ownPrice(BigDecimal tradedYesPrice) {
    return BookSide.yesPrice(outcome, tradedYesPrice);
  }

  public Long getId() {
    return id;
  }

  public Long getPracticeMarketId() {
    return practiceMarketId;
  }

  public Long getUserId() {
    return userId;
  }

  public Outcome getOutcome() {
    return outcome;
  }

  public Side getSide() {
    return side;
  }

  public BigDecimal getPrice() {
    return price;
  }

  public long getQuantity() {
    return quantity;
  }

  public long getRemaining() {
    return remaining;
  }

  public Status getStatus() {
    return status;
  }

  public CancelReason getCancelReason() {
    return cancelReason;
  }

  BookSide getBookSide() {
    return bookSide;
  }

  BigDecimal getYesPrice() {
    return yesPrice;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
