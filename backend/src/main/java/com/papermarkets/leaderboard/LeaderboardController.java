package com.papermarkets.leaderboard;

import com.papermarkets.common.PageResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/leaderboard")
class LeaderboardController {

  private final LeaderboardService leaderboard;

  LeaderboardController(LeaderboardService leaderboard) {
    this.leaderboard = leaderboard;
  }

  @GetMapping
  PageResponse<LeaderboardEntry> page(
      @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page,
      @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size) {
    return leaderboard.page(page, size);
  }
}
