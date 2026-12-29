package com.papermarkets.market;

import com.papermarkets.common.PageResponse;
import com.papermarkets.market.dto.MarketDetail;
import com.papermarkets.market.dto.MarketSummary;
import com.papermarkets.market.dto.OrderBookResponse;
import com.papermarkets.market.dto.SportCount;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1")
class MarketController {

  private final MarketQueryService markets;
  private final PriceStreamService stream;

  MarketController(MarketQueryService markets, PriceStreamService stream) {
    this.markets = markets;
    this.stream = stream;
  }

  @GetMapping("/markets")
  PageResponse<MarketSummary> search(
      @RequestParam(required = false) @Size(max = 100) String q,
      @RequestParam(required = false) Category category,
      @RequestParam(required = false) Sport sport,
      @RequestParam(required = false) MarketSource source,
      @RequestParam(defaultValue = "VOLUME") MarketSort sort,
      @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page,
      @RequestParam(defaultValue = "24") @Min(1) @Max(60) int size) {
    return markets.search(q, category, sport, source, sort, page, size);
  }

  /** The sports that have open markets, the largest first. */
  @GetMapping("/markets/sports")
  List<SportCount> sports() {
    return markets.sports();
  }

  /** The most traded open questions, mixed so that no topic fills the list. */
  @GetMapping("/markets/hot")
  List<MarketSummary> hot() {
    return markets.hot();
  }

  @GetMapping("/markets/{id}")
  MarketDetail detail(@PathVariable long id) {
    return markets.detail(id);
  }

  @GetMapping("/markets/{id}/book")
  OrderBookResponse book(@PathVariable long id) {
    return markets.orderBook(id);
  }

  @GetMapping("/markets/{id}/history")
  List<PricePoint> history(
      @PathVariable long id, @RequestParam(defaultValue = "WEEK") HistoryRange range) {
    return markets.history(id, range);
  }

  @GetMapping(path = "/stream/prices", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  ResponseEntity<SseEmitter> prices(@RequestParam Set<Long> marketIds, HttpServletRequest request) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .header("X-Accel-Buffering", "no")
        .body(stream.open(marketIds, request.getRemoteAddr()));
  }
}
