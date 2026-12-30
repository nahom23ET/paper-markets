# Paper Markets

Trade real prediction markets with simulated credits. Prices, order books and results come live from Polymarket
and Kalshi. There is no real money and no crypto, and no order ever leaves the app.

**Live: https://paper-markets-nahom.vercel.app** (the first page after a quiet time takes about 15 seconds, because the free server sleeps)

[![CI](https://github.com/nahom23ET/paper-markets/actions/workflows/ci.yml/badge.svg)](https://github.com/nahom23ET/paper-markets/actions/workflows/ci.yml)

![The home page with the hottest questions right now](docs/images/home.png)

![A market with its price chart, order book and trade ticket](docs/images/market.png)

## What it does
- **Real markets.** Thousands of open markets with search, categories, price charts, order books and live prices.
- **Paper trading.** Buy and sell Yes or No at the real best bid or ask, limited to the size shown there.
  Old quotes are refused.
- **Demo account.** One click opens an account of your own with a month of example trades at real past prices.
- **Portfolio and payouts.** Live value and a chart of it over time, profit and loss, trade history, and payouts from the real results.
- **Analytics.** Win rate, Brier score, and a calibration chart that compares entry prices with outcomes.
- **Practice exchange.** Copies of real markets where users trade with each other through a matching engine:
  limit orders, price-time priority, partial fills, cancelling and self-trade prevention. Clearly marked bots keep orders near the real price.
- **Leaderboard** by account value.

## Architecture

```mermaid
flowchart LR
  browser["Browser<br/>React, TanStack Query"]
  subgraph vercel["Vercel"]
    static["Static frontend"]
    route["/api route"]
    wake["Wake-up every 6 hours"]
  end
  subgraph app["Spring Boot, one modular monolith in a container on Vercel"]
    web["Web layer<br/>sessions, CSRF, rate limits, SSE"]
    trading["trading<br/>portfolio<br/>analytics<br/>leaderboard"]
    practice["practice<br/>matching engine"]
    settlement["settlement"]
    ledger["account<br/>append-only ledger"]
    market["market<br/>sync, quotes, cache"]
    adapters["Exchange adapters<br/>timeout, retry, circuit breaker"]
  end
  db[("PostgreSQL<br/>on Supabase")]
  poly["Polymarket API"]
  kalshi["Kalshi API"]

  browser --> static
  browser --> route --> web
  wake -- "private" --> web
  web --> trading & practice & market
  trading --> ledger
  practice --> ledger
  settlement --> ledger
  trading --> market
  settlement --> market
  market --> adapters
  adapters -- "read only" --> poly & kalshi
  ledger & market --> db
```

### How a trade stays correct
1. The browser sends an `Idempotency-Key`. A repeated request returns the first result and never trades twice.
2. The server fetches the order book **before** it opens a transaction, so no lock waits for a network call.
3. In one transaction it locks the market row and then the account row, checks the quote again, and writes the
   trade, the position and the ledger entry.
4. Database constraints are the last line of defence: a balance can never go below zero, and the ledger can only grow.

## Tech
Java 25, Spring Boot 4.2 (Web, Security, Data JPA, Validation), PostgreSQL 17, Flyway, Resilience4j, Caffeine.
React 19 with JavaScript, Vite, Tailwind, TanStack Query, Recharts.
JUnit, Mockito, Testcontainers, Vitest, Playwright, Docker Compose, GitHub Actions.

## Run it
You need Docker.

```
cp .env.example .env
docker compose up --build
```

Open http://localhost:5173. The first markets appear after about a minute. The API documentation is at
http://localhost:8080/api/v1/docs.

For development you need JDK 25 and Node 26. The commands are in [CLAUDE.md](CLAUDE.md).

## Tests
| What | How many | Runs on |
|---|---|---|
| Backend unit tests | 62 | Every push |
| Backend integration tests on a real PostgreSQL | 88 | Every push |
| Frontend tests | 44 | Every push |
| Browser tests against live exchange data | 6 | By hand, because they depend on the exchanges |

One integration test sends 320 random orders from 8 users at once, and then checks that no credit appeared or
disappeared. Under load on a laptop the app answered 256 requests per second without an error, see
[load test](docs/load-test.md).

## Design decisions
- [1. A modular monolith](docs/adr/0001-modular-monolith.md)
- [2. Sessions in cookies instead of tokens](docs/adr/0002-session-cookies.md)
- [3. Row locks and an append-only ledger](docs/adr/0003-row-locks-and-ledger.md)
- [4. How paper trades are filled](docs/adr/0004-fills-from-real-quotes.md)
- [5. Practice exchange with separate credits](docs/adr/0005-practice-exchange.md)
- [6. Server-sent events for live prices](docs/adr/0006-server-sent-events.md)
- [7. A sleeping server on free hosting](docs/adr/0007-deployment.md)
- [8. Practice bots and demo accounts](docs/adr/0008-bots-and-demo-accounts.md)

See also the [security review](docs/security-review.md).

## Known limits
- Paper trades do not move the real market, so large traders have it easier here than in reality.
- Rate limits, caches and live streams live in the memory of each server, so limits count per server.
- The server sleeps when nobody visits. Prices and payouts then update every 6 hours, and within seconds of the next visit.
- There is no email address on accounts, so a forgotten password cannot be reset.
- Demo accounts cannot be opened again after logging out.

Not affiliated with Polymarket or Kalshi.
