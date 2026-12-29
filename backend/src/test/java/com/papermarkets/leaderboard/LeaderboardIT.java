package com.papermarkets.leaderboard;

import static com.papermarkets.support.Exchange.order;
import static com.papermarkets.support.Exchange.trade;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.papermarkets.IntegrationTest;
import com.papermarkets.common.PageResponse;
import com.papermarkets.support.Exchange;
import com.papermarkets.support.TestUser;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class LeaderboardIT {

  @Autowired MockMvc mvc;
  @Autowired Exchange exchange;
  @Autowired LeaderboardService leaderboard;

  @Test
  void ranksByValueIncludingOpenPositions() throws Exception {
    TestUser winner = TestUser.signUp(mvc);
    TestUser loser = TestUser.signUp(mvc);
    TestUser idle = TestUser.signUp(mvc);
    long market = exchange.listMarket("0.40", "5000", "0.42", "5000");
    trade(winner, order(market, "YES", "BUY", "1000", "0.42")).andExpect(status().isCreated());
    trade(loser, order(market, "NO", "BUY", "1000", "0.60")).andExpect(status().isCreated());
    exchange.setBook(market, "0.90", "5000", "0.92", "5000");

    List<LeaderboardEntry> all = leaderboard.page(0, 100).items();
    LeaderboardEntry first = find(all, winner);
    LeaderboardEntry second = find(all, loser);
    // 10,000 - 420 + 1,000 x 0.90, and 10,000 - 600 + 1,000 x (1 - 0.92)
    assertThat(first.accountValue()).isEqualByComparingTo("10480");
    assertThat(first.profit()).isEqualByComparingTo("480");
    assertThat(second.accountValue()).isEqualByComparingTo("9480");
    assertThat(first.rank()).isLessThan(second.rank());
    assertThat(all).noneMatch(e -> e.username().equals(idle.name));
  }

  @Test
  void isPublicPagedAndExposesOnlyFourFields() throws Exception {
    long market = exchange.listMarket("0.40", "5000", "0.42", "5000");
    for (int i = 0; i < 2; i++) {
      trade(TestUser.signUp(mvc), order(market, "YES", "BUY", "1", "0.42"));
    }
    mvc.perform(get("/api/v1/leaderboard?size=1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items.length()").value(1))
        .andExpect(jsonPath("$.items[0]", aMapWithSize(4)));
    PageResponse<LeaderboardEntry> first = leaderboard.page(0, 1);
    PageResponse<LeaderboardEntry> second = leaderboard.page(1, 1);
    assertThat(second.items().getFirst().rank())
        .isGreaterThanOrEqualTo(first.items().getFirst().rank());
    assertThat(second.items().getFirst().username())
        .isNotEqualTo(first.items().getFirst().username());
  }

  private static LeaderboardEntry find(List<LeaderboardEntry> all, TestUser user) {
    return all.stream().filter(e -> e.username().equals(user.name)).findFirst().orElseThrow();
  }
}
