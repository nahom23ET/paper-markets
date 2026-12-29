package com.papermarkets.market;

import com.papermarkets.market.adapter.MarketDataProvider;
import com.papermarkets.market.adapter.ProviderUnavailableException;
import java.time.Clock;
import java.time.Duration;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;

/** Copies exchange data into our database. One exchange failing never stops the other. */
@Service
public class MarketSyncService {

  private static final Logger log = LoggerFactory.getLogger(MarketSyncService.class);
  private static final Duration STALE_AFTER = Duration.ofMinutes(4);
  private static final int REFRESH_LIMIT = 300;

  private final Map<MarketSource, MarketDataProvider> providers = new EnumMap<>(MarketSource.class);
  private final MarketRepository markets;
  private final MarketWriter writer;
  private final Clock clock;

  MarketSyncService(
      List<MarketDataProvider> providers,
      MarketRepository markets,
      MarketWriter writer,
      Clock clock) {
    providers.forEach(p -> this.providers.put(p.source(), p));
    this.markets = markets;
    this.writer = writer;
    this.clock = clock;
  }

  /** Finds active markets, then refreshes known ones that discovery no longer returns. */
  public void sync(MarketSource source) {
    MarketDataProvider provider = providers.get(source);
    try {
      List<MarketSnapshot> found = provider.discoverMarkets();
      writer.upsert(found);
      List<String> stale =
          markets
              .findStale(source, clock.instant().minus(STALE_AFTER), Limit.of(REFRESH_LIMIT))
              .stream()
              .map(Market::getExternalId)
              .toList();
      if (!stale.isEmpty()) {
        writer.upsert(provider.fetchMarkets(stale));
      }
      log.info("Synced {}: {} discovered, {} refreshed", source, found.size(), stale.size());
    } catch (ProviderUnavailableException e) {
      log.warn("Sync of {} failed, keeping existing data: {}", source, e.getCause().toString());
    }
  }

  /** Refreshes exactly these markets now. Throws when an exchange cannot answer. */
  public void refresh(Collection<Market> targets) {
    targets.stream()
        .collect(
            Collectors.groupingBy(
                Market::getSource, Collectors.mapping(Market::getExternalId, Collectors.toList())))
        .forEach((source, ids) -> writer.upsert(providers.get(source).fetchMarkets(ids)));
  }
}
