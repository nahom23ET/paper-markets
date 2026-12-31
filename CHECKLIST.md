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
- [x] Win rate
- [x] Calibration of entry price against outcome

## 7. Leaderboard
- [x] Ranked by account value, paginated, exposes no private data

## 8. Matching engine
- [x] Practice markets copy real ones and settle from the same result
- [x] Limit orders, price-time priority, partial fills, cancel
- [x] Self-trade prevention, reserved balances
- [x] A Yes and No pair costs 1 credit, and collateral always matches open pairs

## 9. Hardening
- [x] Structured logging, health checks
- [x] Concurrency tests and a load test with recorded results
- [x] OWASP Top 10 review written down

## 10. Deploy
- [x] Java host chosen by Nahom: Vercel, free plan
- [x] Database on Supabase, frontend and backend on Vercel under one address
- [x] Tested live: demo, trading, live prices, practice, analytics, leaderboard, logout, private addresses
- [ ] Sign-up with a password on the live site
- [ ] First scheduled wake-up seen in the database

## 11. Docs
- [x] README, architecture diagram, ADRs
- [ ] Interview quiz

## 12. Try everything as a visitor, and make a first visit worth it
- [x] Bugs found by using the app are fixed, each with a test where one is possible
- [x] Account value over time on the portfolio, thinned out as it gets older
- [x] Practice bots around the real price, marked as bots, under the same rules as people
- [x] One-click demo account with real past markets, off the leaderboard and rate limited

## 13. Sports and hottest picks (Nahom's feedback)
- [x] Choosing Sports shows the sports that have open markets, and each one filters the list
- [x] The home page shows several of the most traded open questions with pictures, not one banner
- [x] Thousands of open markets: the 4,000 most traded of Polymarket, and every Kalshi market with 100 contracts or more a day.
      Kalshi's list is read in steps, and the place in it is kept when the server sleeps
- [x] Finished markets that nobody traded are deleted after 7 days (Kalshi) or 30 days (Polymarket), so the free database does not fill up
- [x] New look: charcoal, one gold accent, green and red only for the two sides, photos and thin lines
- [x] Seen on the live site, which went from 627 to 14,404 open markets

## 14. Demo button and team logos (Nahom's feedback)
- [x] A visitor sees "Try the demo" at the top of the home page (replaced in section 15)
- [x] Game cards show the team or both teams, with logos from the exchange the market is on. A logo that does not load makes way for the old picture or icon
- [x] Logos are looked up once and stored. When the lookup fails, markets still load
- [x] Seen on the live site, where 7,478 of 8,994 sports markets had a logo

## 15. Accounts instead of the demo (Nahom's decision)
- [x] No page offers a demo, and the server refuses to open one
- [x] A visitor sees "Create an account" at the top of the home page, before any market
- [x] Seen on the live site

## 16. Correcting a typo when signing up (reported by Nahom)
- [x] A few letters can be replaced anywhere in a field, also when it is full
- [x] An error disappears as soon as its field is changed, on sign-up and log-in
- [x] An email address typed as a username is explained at once
- [x] Seen on the live site

## 17. Payouts on the trade screen (reported by Nahom)
- [x] Cost, profit and payout count only the shares that can be bought now, as the server does
- [x] Profit and the total that comes back are separate numbers
- [x] The loss when the prediction is wrong is shown before buying
- [x] Seen on the live site

## 18. Open pages update by themselves (after an old tab hid a fix from Nahom)
- [x] Coming back to a tab, or opening another page, loads a new release
- [x] Nobody is interrupted while typing
- [x] Seen on the live site
