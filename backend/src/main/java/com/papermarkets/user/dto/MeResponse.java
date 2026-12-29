package com.papermarkets.user.dto;

import java.math.BigDecimal;

public record MeResponse(
    String username, BigDecimal balance, BigDecimal practiceAvailable, boolean demo) {}
