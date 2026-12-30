package com.papermarkets.market.dto;

import com.papermarkets.market.Category;
import com.papermarkets.market.Market;
import com.papermarkets.market.MarketSource;
import com.papermarkets.market.MarketStatus;
import com.papermarkets.market.Sport;
import java.math.BigDecimal;
import java.time.Instant;

public record MarketSummary(
    long id,
    MarketSource source,
    String title,
    String eventTitle,
    Category category,
    Sport sport,
    String yesLabel,
    String noLabel,
    String imageUrl,
    String logoUrl,
    String otherLogoUrl,
    MarketStatus status,
    BigDecimal yesBid,
    BigDecimal yesAsk,
    BigDecimal lastPrice,
    BigDecimal volume24h,
    Instant closesAt) {

  public static MarketSummary of(Market m) {
    return new MarketSummary(
        m.getId(),
        m.getSource(),
        m.getTitle(),
        m.getEventTitle(),
        m.getCategory(),
        m.getSport(),
        m.getYesLabel(),
        m.getNoLabel(),
        m.getImageUrl(),
        m.getLogoUrl(),
        m.getOtherLogoUrl(),
        m.getStatus(),
        m.getYesBid(),
        m.getYesAsk(),
        m.getLastPrice(),
        m.getVolume24h(),
        m.getClosesAt());
  }
}
