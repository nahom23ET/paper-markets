package com.papermarkets.practice.dto;

import com.papermarkets.market.Outcome;
import com.papermarkets.market.Side;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record PlaceOrderRequest(
    @NotNull(message = "Choose a market.") Long practiceMarketId,
    @NotNull(message = "Choose Yes or No.") Outcome outcome,
    @NotNull(message = "Choose buy or sell.") Side side,
    @NotNull(message = "Enter a price.")
        @DecimalMin(value = "0.01", message = "The lowest price is 0.01.")
        @DecimalMax(value = "0.99", message = "The highest price is 0.99.")
        @Digits(integer = 1, fraction = 2, message = "Use at most 2 decimals.")
        BigDecimal price,
    @NotNull(message = "Enter a number of shares.")
        @Min(value = 1, message = "Enter at least 1 share.")
        @Max(value = 1_000_000, message = "Enter at most 1,000,000 shares.")
        Long quantity) {}
