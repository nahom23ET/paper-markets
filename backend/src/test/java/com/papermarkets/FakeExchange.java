package com.papermarkets;

import com.papermarkets.market.Category;
import com.papermarkets.market.HistoryRange;
import com.papermarkets.market.MarketRef;
import com.papermarkets.market.MarketSnapshot;
import com.papermarkets.market.MarketSource;
import com.papermarkets.market.MarketStatus;
import com.papermarkets.market.OrderBook;
import com.papermarkets.market.OrderBook.Level;
import com.papermarkets.market.PricePoint;
import com.papermarkets.market.Sport;
import com.papermarkets.market.adapter.MarketDataProvider;
import com.papermarkets.market.adapter.ProviderUnavailableException;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** An in-memory exchange, so integration tests control prices, outages and results. */
public class FakeExchange implements MarketDataProvider {

  private final MarketSource source;
  private final Clock clock;
  private final Map<String, MarketSnapshot> markets = new ConcurrentHashMap<>();
  private final Map<String, OrderBook> books = new ConcurrentHashMap<>();
  private final Map<String, List<PricePoint>> histories = new ConcurrentHashMap<>();
  public final AtomicInteger bookCalls = new AtomicInteger();
  public volatile boolean down;

  public FakeExchange(MarketSource source, Clock clock) {
    this.source = source;
    this.clock = clock;
  }

  /** Lists an open market with a unique id and returns that id. */
  public String list(String title, Category category, String volume) {
    String id = "T-" + UUID.randomUUID();
    markets.put(id, snapshot(id, title, category, new BigDecimal(volume), MarketStatus.OPEN, null));
    return id;
  }

  /** Lists an open market with everything the home page shows. */
  public String list(
      String title, String event, Category category, Sport sport, String image, String price) {
    String id = "T-" + UUID.randomUUID();
    MarketSnapshot m =
        snapshot(id, title, category, new BigDecimal("900000"), MarketStatus.OPEN, null);
    BigDecimal quote = new BigDecimal(price);
    markets.put(
        id,
        new MarketSnapshot(
            source,
            id,
            event,
            title,
            m.description(),
            category,
            sport,
            "Yes",
            "No",
            image,
            null,
            null,
            m.sourceUrl(),
            m.yesToken(),
            m.seriesTicker(),
            m.status(),
            quote,
            quote,
            quote,
            m.volume24h(),
            m.volumeTotal(),
            m.openedAt(),
            m.closesAt(),
            null,
            null));
    return id;
  }

  /** Lists an open game market with a real ticker. */
  public void listGame(String ticker, Sport sport, String logo) {
    MarketSnapshot m =
        snapshot(ticker, ticker, Category.SPORTS, BigDecimal.ONE, MarketStatus.OPEN, null);
    markets.put(
        ticker,
        new MarketSnapshot(
            source,
            ticker,
            m.eventTitle(),
            m.title(),
            m.description(),
            m.category(),
            sport,
            m.yesLabel(),
            m.noLabel(),
            null,
            logo,
            null,
            m.sourceUrl(),
            m.yesToken(),
            m.seriesTicker(),
            m.status(),
            m.yesBid(),
            m.yesAsk(),
            m.lastPrice(),
            m.volume24h(),
            m.volumeTotal(),
            m.openedAt(),
            m.closesAt(),
            null,
            null));
  }

  public void setBook(String id, String bid, String bidSize, String ask, String askSize) {
    books.put(
        id,
        OrderBook.of(
            List.of(new Level(new BigDecimal(bid), new BigDecimal(bidSize))),
            List.of(new Level(new BigDecimal(ask), new BigDecimal(askSize))),
            clock.instant()));
  }

  public void setHistory(String id, List<PricePoint> points) {
    histories.put(id, points);
  }

  public void close(String id) {
    change(id, MarketStatus.CLOSED, null);
  }

  public void resolve(String id, String yesPayout) {
    change(id, MarketStatus.RESOLVED, new BigDecimal(yesPayout));
  }

  private void change(String id, MarketStatus status, BigDecimal payout) {
    markets.computeIfPresent(
        id, (key, m) -> snapshot(id, m.title(), m.category(), m.volume24h(), status, payout));
  }

  private MarketSnapshot snapshot(
      String id,
      String title,
      Category category,
      BigDecimal volume,
      MarketStatus status,
      BigDecimal payout) {
    Instant now = clock.instant();
    return new MarketSnapshot(
        source,
        id,
        "Event",
        title,
        "Rules",
        category,
        null,
        "Yes",
        "No",
        null,
        null,
        null,
        "https://example.com/" + id,
        "token-" + id,
        "SERIES",
        status,
        new BigDecimal("0.40"),
        new BigDecimal("0.42"),
        new BigDecimal("0.41"),
        volume,
        volume,
        now.minus(Duration.ofDays(3)),
        now.plus(Duration.ofDays(3)),
        payout,
        payout == null ? null : now);
  }

  @Override
  public MarketSource source() {
    return source;
  }

  @Override
  public void discoverMarkets(Consumer<List<MarketSnapshot>> pages) {
    failIfDown();
    pages.accept(List.copyOf(markets.values()));
  }

  @Override
  public List<MarketSnapshot> fetchMarkets(Collection<String> externalIds) {
    failIfDown();
    return externalIds.stream().map(markets::get).filter(Objects::nonNull).toList();
  }

  @Override
  public Map<String, OrderBook> fetchOrderBooks(Collection<MarketRef> refs) {
    bookCalls.incrementAndGet();
    failIfDown();
    Map<String, OrderBook> found = new HashMap<>();
    for (MarketRef ref : refs) {
      OrderBook book = books.get(ref.externalId());
      if (book != null) {
        found.put(ref.externalId(), new OrderBook(book.bids(), book.asks(), clock.instant()));
      }
    }
    return found;
  }

  @Override
  public List<PricePoint> fetchHistory(MarketRef market, HistoryRange range, Instant openedAt) {
    failIfDown();
    return histories.getOrDefault(
        market.externalId(), List.of(new PricePoint(clock.instant(), new BigDecimal("0.41"))));
  }

  private void failIfDown() {
    if (down) {
      throw new ProviderUnavailableException(source, new IOException("down"));
    }
  }
}
