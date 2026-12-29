package com.papermarkets.market.adapter;

import com.papermarkets.market.MarketSource;

/** Remembers how far an exchange's market list was read, also when the server stops in between. */
public interface SweepPositions {

  /** Empty means the start of the list. */
  String load(MarketSource source);

  void save(MarketSource source, String cursor);
}
