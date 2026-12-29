package com.papermarkets.market.adapter;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** A real HTTP server that plays back canned answers and records what was asked. */
class StubServer implements AutoCloseable {

  record Reply(int status, String body, Duration delay) {}

  private final HttpServer server;
  private final Deque<Reply> replies = new ArrayDeque<>();
  final List<String> requests = new CopyOnWriteArrayList<>();

  StubServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/",
        exchange -> {
          requests.add(
              exchange.getRequestMethod()
                  + " "
                  + URLDecoder.decode(exchange.getRequestURI().toString(), StandardCharsets.UTF_8));
          Reply reply;
          synchronized (replies) {
            reply = replies.size() > 1 ? replies.poll() : replies.peek();
          }
          try {
            Thread.sleep(reply.delay());
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
          }
          byte[] body = reply.body().getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(reply.status(), body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
    server.setExecutor(java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor());
    server.start();
  }

  /** Queues an answer. The last one queued repeats forever. */
  StubServer reply(int status, String body) {
    return reply(status, body, Duration.ZERO);
  }

  StubServer reply(int status, String body, Duration delay) {
    synchronized (replies) {
      replies.add(new Reply(status, body, delay));
    }
    return this;
  }

  String url() {
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  ProviderProperties properties() {
    return new ProviderProperties(
        Duration.ofSeconds(1),
        Duration.ofMillis(400),
        new ProviderProperties.Retry(3, Duration.ofMillis(10)),
        new ProviderProperties.Polymarket(url(), url(), url(), 2),
        new ProviderProperties.Kalshi(url(), 2, Duration.ZERO, new java.math.BigDecimal("100")));
  }

  @Override
  public void close() {
    server.stop(0);
  }
}
