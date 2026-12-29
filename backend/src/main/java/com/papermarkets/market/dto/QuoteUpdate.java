package com.papermarkets.market.dto;

import com.papermarkets.market.OrderBook;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public record QuoteUpdate(long marketId, BigDecimal yesBid, BigDecimal yesAsk, Instant at) {

  public static QuoteUpdate of(long marketId, OrderBook book) {
    return new QuoteUpdate(
        marketId,
        book.bestBid().map(OrderBook.Level::price).orElse(null),
        book.bestAsk().map(OrderBook.Level::price).orElse(null),
        book.fetchedAt());
  }

  public boolean samePrices(QuoteUpdate other) {
    return Objects.equals(yesBid, other.yesBid) && Objects.equals(yesAsk, other.yesAsk);
  }
}
