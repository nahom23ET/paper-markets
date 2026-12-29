package com.papermarkets.portfolio;

import com.papermarkets.common.PageResponse;
import com.papermarkets.portfolio.dto.AccountValue;
import com.papermarkets.portfolio.dto.PayoutResponse;
import com.papermarkets.portfolio.dto.PortfolioSummary;
import com.papermarkets.portfolio.dto.PositionResponse;
import com.papermarkets.portfolio.dto.TradeHistoryItem;
import com.papermarkets.user.CurrentUser;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The user id always comes from the session, never from the request. */
@RestController
@RequestMapping("/api/v1/portfolio")
class PortfolioController {

  private final PortfolioService portfolio;
  private final AccountHistoryService history;

  PortfolioController(PortfolioService portfolio, AccountHistoryService history) {
    this.history = history;
    this.portfolio = portfolio;
  }

  @GetMapping
  PortfolioSummary summary(@AuthenticationPrincipal CurrentUser user) {
    return portfolio.summary(user.id());
  }

  @GetMapping("/history")
  List<AccountValue> history(@AuthenticationPrincipal CurrentUser user) {
    return history.of(user.id());
  }

  @GetMapping("/trades")
  PageResponse<TradeHistoryItem> trades(
      @AuthenticationPrincipal CurrentUser user,
      @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    return portfolio.trades(user.id(), page, size);
  }

  @GetMapping("/payouts")
  PageResponse<PayoutResponse> payouts(
      @AuthenticationPrincipal CurrentUser user,
      @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    return portfolio.payouts(user.id(), page, size);
  }

  @GetMapping("/positions")
  PageResponse<PositionResponse> positions(
      @AuthenticationPrincipal CurrentUser user,
      @RequestParam(required = false) Long marketId,
      @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    return portfolio.positions(user.id(), marketId, page, size);
  }
}
