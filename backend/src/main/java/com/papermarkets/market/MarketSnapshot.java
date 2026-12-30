package com.papermarkets.market;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * What an exchange says about a market right now. Null category, sport, event title, logo or series
 * means "not in this response".
 */
public record MarketSnapshot(
    MarketSource source,
    String externalId,
    String eventTitle,
    String title,
    String description,
    Category category,
    Sport sport,
    String yesLabel,
    String noLabel,
    String imageUrl,
    String logoUrl,
    String otherLogoUrl,
    String sourceUrl,
    String yesToken,
    String seriesTicker,
    MarketStatus status,
    BigDecimal yesBid,
    BigDecimal yesAsk,
    BigDecimal lastPrice,
    BigDecimal volume24h,
    BigDecimal volumeTotal,
    Instant openedAt,
    Instant closesAt,
    BigDecimal yesPayout,
    Instant resolvedAt) {}
