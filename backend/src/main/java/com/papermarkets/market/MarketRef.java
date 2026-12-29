package com.papermarkets.market;

/** The identifiers an exchange needs to look one market up. */
public record MarketRef(String externalId, String yesToken, String seriesTicker) {}
