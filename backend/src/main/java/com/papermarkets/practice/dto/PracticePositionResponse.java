package com.papermarkets.practice.dto;

import com.papermarkets.market.Outcome;
import java.math.BigDecimal;

public record PracticePositionResponse(
    long practiceMarketId,
    String title,
    String outcomeLabel,
    Outcome outcome,
    BigDecimal quantity,
    BigDecimal reserved,
    BigDecimal averagePrice,
    BigDecimal cost) {}
