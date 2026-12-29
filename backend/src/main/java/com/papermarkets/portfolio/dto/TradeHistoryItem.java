package com.papermarkets.portfolio.dto;

import com.papermarkets.market.Outcome;
import com.papermarkets.market.Side;
import java.math.BigDecimal;
import java.time.Instant;

public record TradeHistoryItem(
    long id,
    long marketId,
    String title,
    String outcomeLabel,
    Outcome outcome,
    Side side,
    BigDecimal quantity,
    BigDecimal price,
    BigDecimal amount,
    BigDecimal realizedPnl,
    Instant createdAt) {}
