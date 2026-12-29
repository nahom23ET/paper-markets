package com.papermarkets.analytics;

import static com.papermarkets.support.Exchange.order;
import static com.papermarkets.support.Exchange.trade;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.papermarkets.IntegrationTest;
import com.papermarkets.settlement.SettlementService;
import com.papermarkets.support.Exchange;
import com.papermarkets.support.TestUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class AnalyticsIT {

  @Autowired MockMvc mvc;
  @Autowired Exchange exchange;
  @Autowired SettlementService settlement;

  @Test
  void comparesEntryPricesWithResults() throws Exception {
    TestUser user = TestUser.signUp(mvc);
    // Bought at 0.72 twice: one came true, one did not. Bought at 0.12 once: it came true.
    long first = exchange.listMarket("0.70", "500", "0.72", "500");
    long second = exchange.listMarket("0.70", "500", "0.72", "500");
    long third = exchange.listMarket("0.10", "500", "0.12", "500");
    // Two purchases in one market are one forecast.
    trade(user, order(first, "YES", "BUY", "10", "0.72")).andExpect(status().isCreated());
    trade(user, order(first, "YES", "BUY", "10", "0.72")).andExpect(status().isCreated());
    trade(user, order(second, "YES", "BUY", "10", "0.72")).andExpect(status().isCreated());
    trade(user, order(third, "YES", "BUY", "10", "0.12")).andExpect(status().isCreated());
    exchange.resolve(first, "1");
    exchange.resolve(second, "0");
    exchange.resolve(third, "1");
    settlement.run();

    // Brier: (0.28² + 0.72² + 0.88²) / 3
    user.get("/api/v1/analytics")
        .andExpect(jsonPath("$.closedPositions").value(3))
        .andExpect(jsonPath("$.wins").value(2))
        .andExpect(jsonPath("$.winRate").value(0.6667))
        .andExpect(jsonPath("$.forecasts").value(3))
        .andExpect(jsonPath("$.brierScore").value(0.4571))
        .andExpect(jsonPath("$.calibration[*].from", contains(0.1, 0.7)))
        .andExpect(jsonPath("$.calibration[*].averageEntryPrice", contains(0.12, 0.72)))
        .andExpect(jsonPath("$.calibration[*].averageResult", contains(1.0, 0.5)));
  }

  @Test
  void sellingEarlyCountsForTheWinRateButNotAsAForecastYet() throws Exception {
    TestUser user = TestUser.signUp(mvc);
    long market = exchange.listMarket("0.40", "500", "0.42", "500");
    trade(user, order(market, "YES", "BUY", "10", "0.42")).andExpect(status().isCreated());
    trade(user, order(market, "YES", "SELL", "10", "0.40")).andExpect(status().isCreated());
    user.get("/api/v1/analytics")
        .andExpect(jsonPath("$.closedPositions").value(1))
        .andExpect(jsonPath("$.winRate").value(0.0))
        .andExpect(jsonPath("$.forecasts").value(0))
        .andExpect(jsonPath("$.calibration", hasSize(0)));
  }

  @Test
  void isEmptyForNewUsersAndClosedToGuests() throws Exception {
    TestUser.signUp(mvc)
        .get("/api/v1/analytics")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.winRate").isEmpty())
        .andExpect(jsonPath("$.brierScore").isEmpty());
    mvc.perform(get("/api/v1/analytics")).andExpect(status().isUnauthorized());
  }
}
