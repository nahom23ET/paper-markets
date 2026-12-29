package com.papermarkets.analytics;

import java.math.BigDecimal;
import java.util.List;

/**
 * @param closedPositions positions that were sold completely or paid out
 * @param winRate share of closed positions that made a profit, null without any
 * @param forecasts resolved positions that were bought, the basis for the numbers below
 * @param brierScore mean squared distance between entry price and result. 0 is perfect, 0.25 is a
 *     coin flip.
 */
public record AnalyticsResponse(
    long closedPositions,
    long wins,
    BigDecimal winRate,
    long forecasts,
    BigDecimal brierScore,
    List<CalibrationBin> calibration) {

  /** Everything bought between two prices: what was paid on average, and how often it came true. */
  public record CalibrationBin(
      BigDecimal from,
      BigDecimal to,
      long forecasts,
      BigDecimal averageEntryPrice,
      BigDecimal averageResult) {}
}
