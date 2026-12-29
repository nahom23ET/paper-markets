package com.papermarkets.practice.dto;

import com.papermarkets.market.Outcome;
import com.papermarkets.market.Side;
import com.papermarkets.practice.PracticeOrder;
import java.math.BigDecimal;
import java.time.Instant;

public record OrderResponse(
    long id,
    long practiceMarketId,
    Outcome outcome,
    Side side,
    BigDecimal price,
    long quantity,
    long filled,
    PracticeOrder.Status status,
    PracticeOrder.CancelReason cancelReason,
    Instant createdAt) {

  public static OrderResponse of(PracticeOrder o) {
    return new OrderResponse(
        o.getId(),
        o.getPracticeMarketId(),
        o.getOutcome(),
        o.getSide(),
        o.getPrice(),
        o.getQuantity(),
        o.getQuantity() - o.getRemaining(),
        o.getStatus(),
        o.getCancelReason(),
        o.getCreatedAt());
  }
}
