package com.papermarkets.portfolio;

import com.papermarkets.common.PageResponse;
import com.papermarkets.portfolio.dto.PositionResponse;
import com.papermarkets.user.CurrentUser;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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

  PortfolioController(PortfolioService portfolio) {
    this.portfolio = portfolio;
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
