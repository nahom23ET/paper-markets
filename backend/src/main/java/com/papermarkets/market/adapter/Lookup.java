package com.papermarkets.market.adapter;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Remembers small extras, such as logos, that an exchange only gives in a separate request. */
final class Lookup<V> {

  private static final Logger log = LoggerFactory.getLogger(Lookup.class);
  private static final int MAX_KNOWN = 20_000;

  /** Empty means the exchange was asked and has nothing. */
  private final Map<String, Optional<V>> known = new ConcurrentHashMap<>();

  private final int batch;
  private final Function<List<String>, Map<String, V>> fetch;

  Lookup(int batch, Function<List<String>, Map<String, V>> fetch) {
    this.batch = batch;
    this.fetch = fetch;
  }

  /**
   * Asks for the ids it does not know yet. A failure never stops the sync: the next one retries.
   */
  void learn(Collection<String> ids) {
    if (known.size() > MAX_KNOWN) {
      known.clear();
    }
    List<String> missing =
        ids.stream().filter(id -> !known.containsKey(id)).distinct().sorted().toList();
    try {
      for (List<String> part : Batches.of(missing, batch)) {
        Map<String, V> found = fetch.apply(part);
        part.forEach(id -> known.put(id, Optional.ofNullable(found.get(id))));
      }
    } catch (ProviderUnavailableException e) {
      log.warn("Logos are not available right now: {}", e.getCause().toString());
    }
  }

  Optional<V> get(String id) {
    return known.getOrDefault(id, Optional.empty());
  }
}
