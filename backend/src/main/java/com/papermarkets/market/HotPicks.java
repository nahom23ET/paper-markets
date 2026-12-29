package com.papermarkets.market;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Chooses the questions for the top of the home page from the most traded ones. */
final class HotPicks {

  static final int COUNT = 5;
  private static final int PER_CATEGORY = 2;
  private static final BigDecimal LOW = new BigDecimal("0.05");
  private static final BigDecimal HIGH = new BigDecimal("0.95");

  private HotPicks() {}

  /**
   * Takes the busiest markets that are still undecided. A picture that several events share is a
   * stock image, such as the logo of a league, so those only fill places that stay free. Each event
   * and each picture appears once. Expects markets with a picture, the busiest first.
   */
  static List<Market> choose(List<Market> busiest) {
    Set<String> events = new HashSet<>();
    Set<String> pictures = new HashSet<>();
    Map<String, Long> eventsByPicture =
        busiest.stream()
            .collect(
                Collectors.groupingBy(
                    Market::getImageUrl,
                    Collectors.mapping(
                        HotPicks::event,
                        Collectors.collectingAndThen(Collectors.toSet(), s -> (long) s.size()))));
    List<Market> ownPictureFirst =
        busiest.stream()
            .sorted(Comparator.comparing(m -> eventsByPicture.get(m.getImageUrl()) > 1))
            .toList();
    List<Market> candidates = new ArrayList<>();
    for (Market market : ownPictureFirst) {
      if (undecided(market)
          && !events.contains(event(market))
          && !pictures.contains(market.getImageUrl())) {
        events.add(event(market));
        pictures.add(market.getImageUrl());
        candidates.add(market);
      }
    }
    List<Market> mixed = new ArrayList<>();
    for (Market market : candidates) {
      Map<Category, Long> taken =
          mixed.stream().collect(Collectors.groupingBy(Market::getCategory, Collectors.counting()));
      if (mixed.size() < COUNT && taken.getOrDefault(market.getCategory(), 0L) < PER_CATEGORY) {
        mixed.add(market);
      }
    }
    // On a quiet day one topic may fill the free places after all.
    candidates.stream()
        .filter(m -> !mixed.contains(m))
        .limit(COUNT - mixed.size())
        .toList()
        .forEach(mixed::add);
    return candidates.stream().filter(mixed::contains).toList();
  }

  private static String event(Market m) {
    return m.getSource() + ":" + (m.getEventTitle() == null ? m.getTitle() : m.getEventTitle());
  }

  private static boolean undecided(Market m) {
    BigDecimal price = m.getLastPrice();
    if (m.getYesBid() != null && m.getYesAsk() != null) {
      price = m.getYesBid().add(m.getYesAsk()).divide(BigDecimal.TWO);
    }
    return price != null && price.compareTo(LOW) >= 0 && price.compareTo(HIGH) <= 0;
  }
}
