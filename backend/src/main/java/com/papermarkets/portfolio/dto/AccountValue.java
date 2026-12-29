package com.papermarkets.portfolio.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** What an account was worth at one moment. */
public record AccountValue(Instant at, BigDecimal value) {}
