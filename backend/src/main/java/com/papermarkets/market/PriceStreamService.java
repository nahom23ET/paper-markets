package com.papermarkets.market;

import com.papermarkets.common.ApiException;
import com.papermarkets.market.dto.QuoteUpdate;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Pushes price changes to browsers. Only markets that somebody is watching are polled. */
@Service
public class PriceStreamService {

  static final int MAX_MARKETS_PER_STREAM = 60;
  static final int MAX_STREAMS_PER_ADDRESS = 10;
  private static final int MAX_STREAMS = 500;

  /** Each watched market is polled at an exchange, so visitors together may not watch them all. */
  private static final int MAX_WATCHED = 600;

  private record Viewer(String address, Set<Long> marketIds) {}

  private final Map<SseEmitter, Viewer> streams = new ConcurrentHashMap<>();
  private final Map<Long, QuoteUpdate> lastSent = new ConcurrentHashMap<>();
  private final MarketRepository markets;
  private final QuoteService quotes;
  private final Duration lifetime;

  PriceStreamService(
      MarketRepository markets,
      QuoteService quotes,
      @Value("${app.stream-lifetime}") Duration lifetime) {
    this.markets = markets;
    this.quotes = quotes;
    this.lifetime = lifetime;
  }

  public SseEmitter open(Set<Long> marketIds, String address) {
    if (marketIds.isEmpty() || marketIds.size() > MAX_MARKETS_PER_STREAM) {
      throw ApiException.badRequest(
          "TOO_MANY_MARKETS", "Ask for 1 to " + MAX_MARKETS_PER_STREAM + " markets.");
    }
    if (streams.size() >= MAX_STREAMS) {
      throw new ApiException(
          HttpStatus.SERVICE_UNAVAILABLE, "STREAMS_FULL", "Live prices are busy. Try again soon.");
    }
    if (streams.values().stream().filter(v -> v.address().equals(address)).count()
        >= MAX_STREAMS_PER_ADDRESS) {
      throw new ApiException(
          HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_STREAMS", "Close some other tabs first.");
    }
    SseEmitter emitter = new SseEmitter(lifetime.toMillis());
    emitter.onCompletion(() -> streams.remove(emitter));
    emitter.onTimeout(emitter::complete);
    emitter.onError(e -> streams.remove(emitter));
    streams.put(emitter, new Viewer(address, Set.copyOf(marketIds)));
    // Something must be sent at once, or proxies hold the response headers back.
    send(emitter, SseEmitter.event().comment("connected").reconnectTime(3000));
    marketIds.stream()
        .map(lastSent::get)
        .filter(update -> update != null)
        .forEach(update -> send(emitter, event(update)));
    return emitter;
  }

  /** Polls every watched market once and sends each change to the streams that asked for it. */
  public void publishChanges() {
    Set<Long> watched =
        streams.values().stream()
            .flatMap(viewer -> viewer.marketIds().stream())
            .distinct()
            .limit(MAX_WATCHED)
            .collect(Collectors.toUnmodifiableSet());
    lastSent.keySet().retainAll(watched);
    if (watched.isEmpty()) {
      return;
    }
    List<Market> open =
        markets.findAllById(watched).stream()
            .filter(m -> m.getStatus() == MarketStatus.OPEN)
            .toList();
    quotes
        .refresh(open)
        .forEach((id, book) -> {
          QuoteUpdate update = QuoteUpdate.of(id, book);
          QuoteUpdate previous = lastSent.put(id, update);
          if (previous == null || !previous.samePrices(update)) {
            streams.forEach((emitter, viewer) -> {
              if (viewer.marketIds().contains(id)) {
                send(emitter, event(update));
              }
            });
          }
        });
  }

  public void heartbeat() {
    streams.keySet().forEach(emitter -> send(emitter, SseEmitter.event().comment("ping")));
  }

  int openStreams() {
    return streams.size();
  }

  private static SseEmitter.SseEventBuilder event(QuoteUpdate update) {
    return SseEmitter.event().name("quote").data(update, MediaType.APPLICATION_JSON);
  }

  private void send(SseEmitter emitter, SseEmitter.SseEventBuilder event) {
    try {
      emitter.send(event);
    } catch (IOException | IllegalStateException e) {
      streams.remove(emitter);
    }
  }
}
