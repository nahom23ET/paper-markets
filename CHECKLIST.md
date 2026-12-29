# Checklist

A box is ticked only after the behaviour was seen working, by a test or in the running app.

## 0. Repo setup
- [x] JDK 25, Node 26, Docker and GitHub CLI present. Maven comes from the Maven Wrapper.
- [x] `docker compose up` runs the database, backend and frontend, and `/api` is proxied
- [x] Backend checks: Spotless, unit tests, integration tests on Testcontainers
- [x] Frontend checks: ESLint, Vitest, production build
- [x] GitHub Actions workflow written (backend, frontend, secret scan)
- [x] Private GitHub repository `paper-markets` created and pushed
- [x] GitHub Actions run is green

## 1. Market data
- [x] Polymarket and Kalshi adapters behind one interface, read-only
- [x] Timeouts, retries with exponential backoff, circuit breaker, caching
- [x] Scheduled ingestion that survives one source being down
- [x] Search, category filter, source filter, sort, pagination
- [x] Order book and price history endpoints
- [x] Live prices over SSE
- [x] Market list in the UI

## 2. Auth
- [x] Sign up, login, logout with server-side sessions
- [x] 10,000 starting credits written through the ledger, exactly once
- [x] BCrypt, CSRF protection, session id changes at login, rate limits

## 3. Trading
- [x] Price chart, order book and trade ticket
- [x] Buy and sell Yes and No at the real best bid or ask, up to the displayed size
- [x] Stale quotes, moved prices and closed markets are rejected
- [x] Idempotency keys: a retried request never trades twice
- [x] Concurrent trades cannot overspend

## 4. Portfolio
- [x] Positions with average cost, value, unrealized and realized profit and loss
- [x] Paginated trade history, visible to its owner only

## 5. Settlement
- [x] Scheduled job pays out from real resolutions, including fractional payouts
- [x] Running it twice, or in parallel, pays once

## 6. Analytics
- [ ] Win rate
- [ ] Calibration of entry price against outcome

## 7. Leaderboard
- [ ] Ranked by account value, paginated, exposes no private data

## 8. Matching engine
- [ ] Practice markets copy real ones and settle from the same result
- [ ] Limit orders, price-time priority, partial fills, cancel
- [ ] Self-trade prevention, reserved balances
- [ ] A Yes and No pair costs 1 credit, and collateral always matches open pairs

## 9. Hardening
- [ ] Structured logging, health checks
- [ ] Concurrency tests and a load test with recorded results
- [ ] OWASP Top 10 review written down

## 10. Deploy
- [ ] Java host chosen by Nahom
- [ ] Database on Supabase, frontend on Vercel with `/api` proxied
- [ ] Tested live

## 11. Docs
- [ ] README, architecture diagram, ADRs
- [ ] Interview quiz
