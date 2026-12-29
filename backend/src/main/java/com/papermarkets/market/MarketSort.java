package com.papermarkets.market;

import org.springframework.data.domain.Sort;

public enum MarketSort {
  VOLUME(Sort.by(Sort.Direction.DESC, "volume24h")),
  CLOSING(Sort.by(Sort.Direction.ASC, "closesAt")),
  NEWEST(Sort.by(Sort.Order.desc("openedAt").nullsLast()));

  private final Sort sort;

  MarketSort(Sort sort) {
    // The id makes the order total, so rows never repeat or vanish between pages.
    this.sort = sort.and(Sort.by("id"));
  }

  Sort sort() {
    return sort;
  }
}
