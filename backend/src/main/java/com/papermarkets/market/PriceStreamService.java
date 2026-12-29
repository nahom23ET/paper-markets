package com.papermarkets.market;

import com.papermarkets.common.ApiException;
import com.papermarkets.market.dto.QuoteUpdate;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Pushes price changes to browsers. Only markets that somebody is watching are polled. */
@Service
public class PriceStreamService {

  static final int MAX_MARKETS_PER_STREAM = 60;
  private static final int MAX_STREAMS = 500;
  private static final long STREAM_LIFETIME_MS = 30 * 60 * 1000L;

  private final Map<SseEmitter, Set<Long>> streams = new ConcurrentHashMap<>();
  private final Map<Long, QuoteUpdate> lastSent = new ConcurrentHashMap<>();
  private final MarketRepository markets;
  private final QuoteService quotes;

  PriceStreamService(MarketRepository markets, QuoteService quotes) {
    this.markets = markets;
    this.quotes = quotes;
  }

  public SseEmitter open(Set<Long> marketIds) {
    if (marketIds.isEmpty() || marketIds.size() > MAX_MARKETS_PER_STREAM) {
      throw ApiException.badRequest(
          "TOO_MANY_MARKETS", "Ask for 1 to " + MAX_MARKETS_PER_STREAM + " markets.");
    }
    if (streams.size() >= MAX_STREAMS) {
      throw new ApiException(
          HttpStatus.SERVICE_UNAVAILABLE, "STREAMS_FULL", "Live prices are busy. Try again soon.");
    }
    SseEmitter emitter = new SseEmitter(STREAM_LIFETIME_MS);
    emitter.onCompletion(() -> streams.remove(emitter));
    emitter.onTimeout(emitter::complete);
    emitter.onError(e -> streams.remove(emitter));
    streams.put(emitter, Set.copyOf(marketIds));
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
        streams.values().stream().flatMap(Set::stream).collect(Collectors.toUnmodifiableSet());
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
            streams.forEach((emitter, ids) -> {
              if (ids.contains(id)) {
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
