package com.papermarkets.portfolio.dto;

import com.papermarkets.market.MarketStatus;
import com.papermarkets.market.Outcome;
import java.math.BigDecimal;

/** An open position. {@code markPrice} is what one share could be sold for now. */
public record PositionResponse(
    long marketId,
    String title,
    String outcomeLabel,
    MarketStatus marketStatus,
    Outcome outcome,
    BigDecimal quantity,
    BigDecimal averagePrice,
    BigDecimal cost,
    BigDecimal markPrice,
    BigDecimal value,
    BigDecimal unrealizedPnl) {}
