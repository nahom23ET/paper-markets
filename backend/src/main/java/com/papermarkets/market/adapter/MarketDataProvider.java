package com.papermarkets.market.adapter;

import com.papermarkets.market.HistoryRange;
import com.papermarkets.market.MarketRef;
import com.papermarkets.market.MarketSnapshot;
import com.papermarkets.market.MarketSource;
import com.papermarkets.market.OrderBook;
import com.papermarkets.market.PricePoint;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Read-only view of one exchange. There is deliberately no method that could place an order.
 *
 * <p>Every method throws {@link ProviderUnavailableException} when the exchange cannot answer.
 */
public interface MarketDataProvider {

  MarketSource source();

  /**
   * Hands over active markets page by page, so what was read is kept when a later page fails.
   * Calling it repeatedly covers more of the exchange.
   */
  void discoverMarkets(Consumer<List<MarketSnapshot>> pages);

  /** Current state of known markets, open or not. Unknown ids are left out. */
  List<MarketSnapshot> fetchMarkets(Collection<String> externalIds);

  /** Well-known markets that were decided after this time. Not every exchange can list them. */
  default List<MarketSnapshot> fetchFinished(Instant since) {
    return List.of();
  }

  /** Books keyed by external id. Markets without a book are left out. */
  Map<String, OrderBook> fetchOrderBooks(Collection<MarketRef> markets);

  /** Yes prices, oldest first. */
  List<PricePoint> fetchHistory(MarketRef market, HistoryRange range, Instant openedAt);
}
