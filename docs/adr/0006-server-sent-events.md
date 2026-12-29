# 6. Server-sent events for live prices

**Decision.** Prices are pushed with server-sent events. The server polls only markets that somebody is
watching and sends only changes.

**Why.** Prices flow in one direction. SSE is plain HTTP, passes through the proxy, sends cookies, and the browser
reconnects by itself. WebSockets would add a second protocol for a direction nobody uses. Many viewers of one market
cost one request to the exchange.

**Price.** Vercel ends a proxied request after 120 seconds, so production closes each stream after 110 seconds and the browser
opens a new one. Prices can be a few seconds old.
