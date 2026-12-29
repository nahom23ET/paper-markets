package com.papermarkets.market;

import java.util.Collection;
import java.util.Map;

/** One category list for both exchanges, which each use their own names. */
public enum Category {
  POLITICS,
  SPORTS,
  CRYPTO,
  ECONOMICS,
  TECH,
  CULTURE,
  CLIMATE,
  OTHER;

  private static final Map<String, Category> KALSHI =
      Map.ofEntries(
          Map.entry("Politics", POLITICS),
          Map.entry("Elections", POLITICS),
          Map.entry("World", POLITICS),
          Map.entry("Sports", SPORTS),
          Map.entry("Crypto", CRYPTO),
          Map.entry("Economics", ECONOMICS),
          Map.entry("Financials", ECONOMICS),
          Map.entry("Companies", ECONOMICS),
          Map.entry("Science and Technology", TECH),
          Map.entry("Commodities", ECONOMICS),
          Map.entry("AI", TECH),
          Map.entry("Entertainment", CULTURE),
          Map.entry("Mentions", CULTURE),
          Map.entry("Social", CULTURE),
          Map.entry("Climate and Weather", CLIMATE));

  /** Checked in this order, because one Polymarket event carries many tags. */
  private static final Map<Category, java.util.Set<String>> POLYMARKET =
      new java.util.EnumMap<>(Category.class);

  static {
    POLYMARKET.put(SPORTS, java.util.Set.of("sports", "esports", "games"));
    POLYMARKET.put(CRYPTO, java.util.Set.of("crypto", "crypto-prices", "bitcoin", "ethereum"));
    POLYMARKET.put(
        ECONOMICS,
        java.util.Set.of("economy", "finance", "business", "fed", "stocks", "economic-policy"));
    POLYMARKET.put(CLIMATE, java.util.Set.of("weather", "climate", "climate-science"));
    POLYMARKET.put(TECH, java.util.Set.of("tech", "ai", "science", "space"));
    POLYMARKET.put(
        POLITICS, java.util.Set.of("politics", "geopolitics", "elections", "world", "trump"));
    POLYMARKET.put(
        CULTURE, java.util.Set.of("pop-culture", "culture", "entertainment", "movies", "music"));
  }

  public static Category fromKalshi(String name) {
    return KALSHI.getOrDefault(name, OTHER);
  }

  public static Category fromPolymarketTags(Collection<String> slugs) {
    for (Category category :
        new Category[] {SPORTS, CRYPTO, ECONOMICS, CLIMATE, TECH, POLITICS, CULTURE}) {
      if (POLYMARKET.get(category).stream().anyMatch(slugs::contains)) {
        return category;
      }
    }
    return OTHER;
  }
}
