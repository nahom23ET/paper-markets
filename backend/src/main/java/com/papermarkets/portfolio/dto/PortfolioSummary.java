package com.papermarkets.portfolio.dto;

import java.math.BigDecimal;

/** {@code equity} is cash plus what all open positions could be sold for now. */
public record PortfolioSummary(
    BigDecimal cash,
    BigDecimal positionsValue,
    BigDecimal equity,
    BigDecimal unrealizedPnl,
    BigDecimal realizedPnl) {}
