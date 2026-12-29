package com.papermarkets.market;

import java.math.BigDecimal;
import java.time.Instant;

public record PricePoint(Instant at, BigDecimal price) {}
