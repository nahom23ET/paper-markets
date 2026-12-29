package com.papermarkets.trading;

import com.papermarkets.common.RateLimiter;
import com.papermarkets.trading.dto.TradeRequest;
import com.papermarkets.trading.dto.TradeResponse;
import com.papermarkets.user.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/trades")
class TradeController {

  private final TradeService trades;
  private final RateLimiter limiter;

  TradeController(TradeService trades, RateLimiter limiter) {
    this.trades = trades;
    this.limiter = limiter;
  }

  /** 201 for a new trade, 200 when the key was seen before and the first result is returned. */
  @PostMapping
  ResponseEntity<TradeResponse> trade(
      @AuthenticationPrincipal CurrentUser user,
      @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9_-]{8,64}") String key,
      @Valid @RequestBody TradeRequest request) {
    limiter.checkTrade(user.id());
    TradeService.Result result = trades.trade(user.id(), key, request);
    return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
        .body(TradeResponse.of(result.trade()));
  }
}
