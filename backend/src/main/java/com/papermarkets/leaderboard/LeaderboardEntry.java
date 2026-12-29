package com.papermarkets.leaderboard;

import java.math.BigDecimal;

/** The username is the only personal data here, and people pick it knowing it is shown. */
public record LeaderboardEntry(
    long rank, String username, BigDecimal accountValue, BigDecimal profit) {}
