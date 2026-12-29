package com.papermarkets.market;

import com.papermarkets.common.ApiException;
import com.papermarkets.common.PageResponse;
import com.papermarkets.market.adapter.ProviderUnavailableException;
import com.papermarkets.market.dto.MarketDetail;
import com.papermarkets.market.dto.MarketSummary;
import com.papermarkets.market.dto.OrderBookResponse;
import com.papermarkets.market.dto.SportCount;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

@Service
public class MarketQueryService {

  private static final int BOOK_DEPTH = 12;
  private static final int HOT_CANDIDATES = 200;

  private final MarketRepository markets;
  private final QuoteService quotes;
  private final Clock clock;

  MarketQueryService(MarketRepository markets, QuoteService quotes, Clock clock) {
    this.markets = markets;
    this.quotes = quotes;
    this.clock = clock;
  }

  public PageResponse<MarketSummary> search(
      String text,
      Category category,
      Sport sport,
      MarketSource source,
      MarketSort sort,
      int page,
      int size) {
    Specification<Market> filter =
        (root, query, cb) -> cb.equal(root.get("status"), MarketStatus.OPEN);
    if (text != null && !text.isBlank()) {
      String pattern = "%" + escapeLike(text.strip().toLowerCase(Locale.ROOT)) + "%";
      filter =
          filter.and((root, query, cb) ->
              cb.or(
                  cb.like(cb.lower(root.get("title")), pattern, '\\'),
                  cb.like(cb.lower(root.get("eventTitle")), pattern, '\\')));
    } else {
      // Nobody can trade a market without any price, so only a search shows it.
      filter =
          filter.and((root, query, cb) ->
              cb.or(cb.isNotNull(root.get("yesBid")), cb.isNotNull(root.get("yesAsk"))));
    }
    if (category != null) {
      filter = filter.and((root, query, cb) -> cb.equal(root.get("category"), category));
    }
    if (sport != null) {
      filter = filter.and((root, query, cb) -> cb.equal(root.get("sport"), sport));
    }
    if (source != null) {
      filter = filter.and((root, query, cb) -> cb.equal(root.get("source"), source));
    }
    if (sort == MarketSort.CLOSING) {
      filter =
          filter.and((root, query, cb) -> cb.greaterThan(root.get("closesAt"), clock.instant()));
    }
    return PageResponse.of(
        markets.findAll(filter, PageRequest.of(page, size, sort.sort())), MarketSummary::of);
  }

  public List<SportCount> sports() {
    return markets.countOpenBySport();
  }

  public List<MarketSummary> hot() {
    Specification<Market> open =
        (root, query, cb) ->
            cb.and(
                cb.equal(root.get("status"), MarketStatus.OPEN),
                cb.isNotNull(root.get("imageUrl")));
    List<Market> busiest =
        markets
            .findAll(open, PageRequest.of(0, HOT_CANDIDATES, MarketSort.VOLUME.sort()))
            .getContent();
    return HotPicks.choose(busiest).stream().map(MarketSummary::of).toList();
  }

  public MarketDetail detail(long id) {
    return MarketDetail.of(require(id));
  }

  public OrderBookResponse orderBook(long id) {
    Market market = require(id);
    if (market.getStatus() != MarketStatus.OPEN) {
      return new OrderBookResponse(List.of(), List.of(), clock.instant(), true);
    }
    return quotes
        .book(market)
        .map(book -> {
          OrderBook top = book.top(BOOK_DEPTH);
          return new OrderBookResponse(
              top.bids(), top.asks(), book.fetchedAt(), quotes.isStale(book));
        })
        .orElseThrow(() ->
            ApiException.unavailable(
                "QUOTE_UNAVAILABLE", "The order book is not available right now."));
  }

  public List<PricePoint> history(long id, HistoryRange range) {
    try {
      return quotes.history(require(id), range);
    } catch (ProviderUnavailableException e) {
      throw ApiException.unavailable(
          "HISTORY_UNAVAILABLE", "Price history is not available right now.");
    }
  }

  public Market require(long id) {
    return markets.findById(id).orElseThrow(() -> ApiException.notFound("This market"));
  }

  private static String escapeLike(String text) {
    return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }
}
