package com.papermarkets.support;

import com.papermarkets.FakeExchange;
import com.papermarkets.market.Category;
import com.papermarkets.market.MarketRepository;
import com.papermarkets.market.MarketSyncService;
import com.papermarkets.market.PricePoint;
import com.papermarkets.market.QuoteService;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Lists tradable markets on the fake exchange and copies them into the database. */
@Component
public class Exchange {

  private final FakeExchange polymarket;
  private final MarketSyncService sync;
  private final MarketRepository markets;
  private final QuoteService quotes;
  private final JdbcClient jdbc;

  Exchange(
      FakeExchange polymarket,
      MarketSyncService sync,
      MarketRepository markets,
      QuoteService quotes,
      JdbcClient jdbc) {
    this.polymarket = polymarket;
    this.sync = sync;
    this.markets = markets;
    this.quotes = quotes;
    this.jdbc = jdbc;
  }

  public long listMarket(String bid, String bidSize, String ask, String askSize) {
    String external = polymarket.list("Market " + UUID.randomUUID(), Category.OTHER, "5");
    polymarket.setBook(external, bid, bidSize, ask, askSize);
    sync.sync(polymarket.source());
    return jdbc.sql("SELECT id FROM markets WHERE external_id = ?")
        .param(external)
        .query(Long.class)
        .single();
  }

  public void setBook(long marketId, String bid, String bidSize, String ask, String askSize) {
    polymarket.setBook(externalId(marketId), bid, bidSize, ask, askSize);
    quotes.refresh(markets.findAllById(List.of(marketId)));
  }

  public void setHistory(long marketId, List<PricePoint> points) {
    polymarket.setHistory(externalId(marketId), points);
  }

  /** The exchange closes the market. We only learn about it at the next refresh. */
  public void close(long marketId) {
    polymarket.close(externalId(marketId));
  }

  public void resolve(long marketId, String yesPayout) {
    polymarket.resolve(externalId(marketId), yesPayout);
  }

  public void refresh(long marketId) {
    sync.refresh(markets.findAllById(List.of(marketId)));
  }

  private String externalId(long marketId) {
    return markets.findById(marketId).orElseThrow().getExternalId();
  }

  public static String order(
      long marketId, String outcome, String side, String quantity, String limit) {
    return """
    {"marketId":%d,"outcome":"%s","side":"%s","quantity":%s,"limitPrice":%s}
    """
        .formatted(marketId, outcome, side, quantity, limit);
  }

  public static ResultActions trade(TestUser user, String key, String order) throws Exception {
    return user.send(
        MockMvcRequestBuilders.post("/api/v1/trades").header("Idempotency-Key", key), order);
  }

  public static ResultActions trade(TestUser user, String order) throws Exception {
    return trade(user, UUID.randomUUID().toString(), order);
  }
}
