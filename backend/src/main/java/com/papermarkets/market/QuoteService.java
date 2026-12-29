package com.papermarkets.market;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.papermarkets.market.adapter.MarketDataProvider;
import com.papermarkets.market.adapter.ProviderUnavailableException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** Order books and price history, cached so many viewers cost one upstream request. */
@Service
public class QuoteService {

  /** A quote older than this may be shown, but never traded on. */
  public static final Duration MAX_QUOTE_AGE = Duration.ofSeconds(10);

  private static final Duration REUSE_FOR = Duration.ofSeconds(2);

  private record HistoryKey(long marketId, HistoryRange range) {}

  private final Map<MarketSource, MarketDataProvider> providers = new EnumMap<>(MarketSource.class);
  private final MarketWriter writer;
  private final Clock clock;
  private final Cache<Long, OrderBook> books =
      Caffeine.newBuilder().maximumSize(2_000).expireAfterWrite(Duration.ofMinutes(10)).build();
  private final Cache<HistoryKey, List<PricePoint>> history =
      Caffeine.newBuilder().maximumSize(500).expireAfterWrite(Duration.ofSeconds(60)).build();

  QuoteService(List<MarketDataProvider> providers, MarketWriter writer, Clock clock) {
    this.writer = writer;
    providers.forEach(p -> this.providers.put(p.source(), p));
    this.clock = clock;
  }

  /**
   * The newest book we can get. When the exchange is down this is the last known one, and the
   * caller can tell from {@link #isStale}. Empty when there is no book at all.
   */
  public Optional<OrderBook> book(Market market) {
    OrderBook book;
    try {
      // compute() runs once per key, so simultaneous requests share one upstream call.
      book =
          books
              .asMap()
              .compute(
                  market.getId(),
                  (id, known) -> isOlderThan(known, REUSE_FOR) ? fetch(market) : known);
    } catch (ProviderUnavailableException e) {
      book = books.getIfPresent(market.getId());
    }
    return Optional.ofNullable(book);
  }

  /** Refreshes many books at once and returns the ones that were received. */
  public Map<Long, OrderBook> refresh(Collection<Market> markets) {
    Map<Long, OrderBook> fresh = new HashMap<>();
    markets.stream()
        .collect(Collectors.groupingBy(Market::getSource))
        .forEach((source, group) -> {
          try {
            Map<String, OrderBook> received =
                providers.get(source).fetchOrderBooks(group.stream().map(Market::ref).toList());
            for (Market market : group) {
              OrderBook book = received.get(market.getExternalId());
              if (book != null) {
                fresh.put(market.getId(), book);
              }
            }
          } catch (ProviderUnavailableException e) {
            // Viewers keep the last price until the exchange is back.
          }
        });
    books.putAll(fresh);
    writer.updateQuotes(markets, fresh);
    return fresh;
  }

  public List<PricePoint> history(Market market, HistoryRange range) {
    return history.get(
        new HistoryKey(market.getId(), range),
        key ->
            providers
                .get(market.getSource())
                .fetchHistory(market.ref(), range, market.getOpenedAt()));
  }

  public boolean isStale(OrderBook book) {
    return isOlderThan(book, MAX_QUOTE_AGE);
  }

  private OrderBook fetch(Market market) {
    OrderBook book =
        providers
            .get(market.getSource())
            .fetchOrderBooks(List.of(market.ref()))
            .get(market.getExternalId());
    if (book != null) {
      writer.updateQuotes(List.of(market), Map.of(market.getId(), book));
    }
    return book;
  }

  private boolean isOlderThan(OrderBook book, Duration age) {
    if (book == null) {
      return true;
    }
    Instant now = clock.instant();
    // A time in the future means the server clock was set back, so the real age is unknown.
    return book.fetchedAt().isBefore(now.minus(age)) || book.fetchedAt().isAfter(now);
  }
}
