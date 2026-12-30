package com.papermarkets.practice.dto;

import com.papermarkets.market.Category;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * @param status OPEN, CLOSED (the real market stopped, the result is not known yet) or SETTLED
 * @param realYesBid the quote on the real exchange, for orientation
 * @param bestBid the best Yes bid from users here
 */
public record PracticeMarketSummary(
    long id,
    long marketId,
    String title,
    Category category,
    String yesLabel,
    String noLabel,
    String imageUrl,
    String logoUrl,
    String otherLogoUrl,
    String status,
    Instant closesAt,
    BigDecimal yesPayout,
    BigDecimal realYesBid,
    BigDecimal realYesAsk,
    BigDecimal bestBid,
    BigDecimal bestAsk,
    BigDecimal lastPrice,
    long openPairs) {}
