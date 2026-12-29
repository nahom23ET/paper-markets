package com.papermarkets.portfolio.dto;

import com.papermarkets.market.Outcome;
import java.math.BigDecimal;
import java.time.Instant;

public record PayoutResponse(
    long marketId,
    String title,
    String outcomeLabel,
    Outcome outcome,
    BigDecimal quantity,
    BigDecimal cost,
    BigDecimal payoutPrice,
    BigDecimal amount,
    BigDecimal realizedPnl,
    Instant createdAt) {}
