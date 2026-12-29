package com.papermarkets.market.dto;

import com.papermarkets.market.OrderBook;
import java.time.Instant;
import java.util.List;

/** Always from the Yes side. {@code stale} means it can be shown but not traded on. */
public record OrderBookResponse(
    List<OrderBook.Level> bids, List<OrderBook.Level> asks, Instant fetchedAt, boolean stale) {}
