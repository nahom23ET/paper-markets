package com.papermarkets.market;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The sport of a market in the sports category. Both exchanges describe it with tags. */
public enum Sport {
  // Checked in this order. College football is tagged "football", which means the American game.
  ESPORTS("esports", "video games"),
  SOCCER("soccer"),
  BASKETBALL("basketball", "nba", "wnba", "ncaa-basketball"),
  FOOTBALL("football", "nfl", "cfb"),
  BASEBALL("baseball", "mlb"),
  HOCKEY("hockey", "nhl"),
  CRICKET("cricket"),
  TENNIS("tennis", "atp", "wta"),
  GOLF("golf", "pga"),
  MOTORSPORT("motorsport", "motorsports", "formula1", "f1", "nascar", "racing"),
  FIGHTING("mma", "ufc", "boxing", "wrestling", "combat-sports"),
  RUGBY("rugby"),
  LACROSSE("lacrosse"),
  VOLLEYBALL("volleyball"),
  OLYMPICS("olympics", "2028 olympics", "winter-olympics"),
  CHESS("chess"),
  DARTS("darts"),
  OTHER;

  private final Set<String> tags;

  Sport(String... tags) {
    this.tags = Set.of(tags);
  }

  public static Sport fromTags(Collection<String> tags) {
    List<String> names = tags.stream().map(tag -> tag.toLowerCase(Locale.ROOT)).toList();
    for (Sport sport : values()) {
      if (names.stream().anyMatch(sport.tags::contains)) {
        return sport;
      }
    }
    return OTHER;
  }
}
