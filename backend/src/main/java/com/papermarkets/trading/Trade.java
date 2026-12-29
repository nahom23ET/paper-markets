package com.papermarkets.trading;

import com.papermarkets.market.Outcome;
import com.papermarkets.market.Side;
import com.papermarkets.trading.dto.TradeRequest;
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
@Table(name = "trades")
public class Trade {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private Long userId;
  private Long marketId;

  @Enumerated(EnumType.STRING)
  private Outcome outcome;

  @Enumerated(EnumType.STRING)
  private Side side;

  private BigDecimal requestedQuantity;
  private BigDecimal limitPrice;
  private BigDecimal quantity;
  private BigDecimal price;
  private BigDecimal amount;
  private BigDecimal realizedPnl;
  private String idempotencyKey;
  private Instant createdAt;

  protected Trade() {}

  Trade(
      long userId,
      String idempotencyKey,
      TradeRequest request,
      BigDecimal quantity,
      BigDecimal price,
      BigDecimal amount,
      BigDecimal realizedPnl,
      Instant createdAt) {
    this.userId = userId;
    this.idempotencyKey = idempotencyKey;
    this.marketId = request.marketId();
    this.outcome = request.outcome();
    this.side = request.side();
    this.requestedQuantity = request.quantity();
    this.limitPrice = request.limitPrice();
    this.quantity = quantity;
    this.price = price;
    this.amount = amount;
    this.realizedPnl = realizedPnl;
    this.createdAt = createdAt;
  }

  /** Whether this trade came from exactly this request. */
  boolean answers(TradeRequest request) {
    return marketId.equals(request.marketId())
        && outcome == request.outcome()
        && side == request.side()
        && requestedQuantity.compareTo(request.quantity()) == 0
        && limitPrice.compareTo(request.limitPrice()) == 0;
  }

  public Long getId() {
    return id;
  }

  public Long getMarketId() {
    return marketId;
  }

  public Outcome getOutcome() {
    return outcome;
  }

  public Side getSide() {
    return side;
  }

  public BigDecimal getRequestedQuantity() {
    return requestedQuantity;
  }

  public BigDecimal getQuantity() {
    return quantity;
  }

  public BigDecimal getPrice() {
    return price;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public BigDecimal getRealizedPnl() {
    return realizedPnl;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
