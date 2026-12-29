package com.papermarkets.trading.dto;

import com.papermarkets.market.Outcome;
import com.papermarkets.market.Side;
import com.papermarkets.trading.Trade;
import java.math.BigDecimal;
import java.time.Instant;

/** A fill. {@code quantity} is below {@code requestedQuantity} when the level was too small. */
public record TradeResponse(
    long id,
    long marketId,
    Outcome outcome,
    Side side,
    BigDecimal requestedQuantity,
    BigDecimal quantity,
    BigDecimal price,
    BigDecimal amount,
    BigDecimal realizedPnl,
    Instant createdAt) {

  public static TradeResponse of(Trade t) {
    return new TradeResponse(
        t.getId(),
        t.getMarketId(),
        t.getOutcome(),
        t.getSide(),
        t.getRequestedQuantity(),
        t.getQuantity(),
        t.getPrice(),
        t.getAmount(),
        t.getRealizedPnl(),
        t.getCreatedAt());
  }
}
