package com.papermarkets.trading.dto;

import com.papermarkets.market.Outcome;
import com.papermarkets.market.Side;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * @param limitPrice the price the trader saw. The trade fills at this price or better, or not at
 *     all.
 */
public record TradeRequest(
    @NotNull(message = "Choose a market.") Long marketId,
    @NotNull(message = "Choose Yes or No.") Outcome outcome,
    @NotNull(message = "Choose buy or sell.") Side side,
    @NotNull(message = "Enter a number of shares.")
        @DecimalMin(value = "0.01", message = "Enter at least 0.01 shares.")
        @Digits(integer = 7, fraction = 2, message = "Use at most 2 decimals.")
        BigDecimal quantity,
    @NotNull(message = "A price is needed.")
        @DecimalMin(value = "0", inclusive = false, message = "The price must be above 0.")
        @DecimalMax(value = "1", inclusive = false, message = "The price must be below 1.")
        @Digits(integer = 1, fraction = 6, message = "Use at most 6 decimals.")
        BigDecimal limitPrice) {}
