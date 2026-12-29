package com.papermarkets.practice;

import com.papermarkets.common.PageResponse;
import com.papermarkets.common.RateLimiter;
import com.papermarkets.practice.dto.OrderResponse;
import com.papermarkets.practice.dto.PlaceOrderRequest;
import com.papermarkets.practice.dto.PracticeMarketDetail;
import com.papermarkets.practice.dto.PracticeMarketSummary;
import com.papermarkets.practice.dto.PracticePositionResponse;
import com.papermarkets.user.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/practice")
class PracticeController {

  private final PracticeQueryService queries;
  private final PracticeOrderService orders;
  private final RateLimiter limiter;

  PracticeController(
      PracticeQueryService queries, PracticeOrderService orders, RateLimiter limiter) {
    this.queries = queries;
    this.orders = orders;
    this.limiter = limiter;
  }

  @GetMapping("/markets")
  PageResponse<PracticeMarketSummary> markets(
      @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page,
      @RequestParam(defaultValue = "24") @Min(1) @Max(60) int size) {
    return queries.markets(page, size);
  }

  @GetMapping("/markets/{id}")
  PracticeMarketDetail market(@PathVariable long id) {
    return queries.detail(id);
  }

  @PostMapping("/orders")
  ResponseEntity<OrderResponse> place(
      @AuthenticationPrincipal CurrentUser user,
      @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9_-]{8,64}") String key,
      @Valid @RequestBody PlaceOrderRequest request) {
    limiter.checkTrade(user.id());
    PracticeOrderService.Placed placed = orders.place(user.id(), key, request);
    return ResponseEntity.status(placed.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
        .body(OrderResponse.of(placed.order()));
  }

  @GetMapping("/orders")
  PageResponse<OrderResponse> orders(
      @AuthenticationPrincipal CurrentUser user,
      @RequestParam(required = false) Long practiceMarketId,
      @RequestParam(required = false) PracticeOrder.Status status,
      @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    return queries.orders(user.id(), practiceMarketId, status, page, size);
  }

  @DeleteMapping("/orders/{id}")
  OrderResponse cancel(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
    limiter.checkTrade(user.id());
    return OrderResponse.of(orders.cancel(user.id(), id));
  }

  @GetMapping("/positions")
  PageResponse<PracticePositionResponse> positions(
      @AuthenticationPrincipal CurrentUser user,
      @RequestParam(required = false) Long practiceMarketId,
      @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    return queries.positions(user.id(), practiceMarketId, page, size);
  }
}
