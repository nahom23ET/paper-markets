# Load test

Run on 2026-12-29 with `scripts/load.mjs`: 50 users in a closed loop for 40 seconds, each sending the
next request as soon as the last one is answered. 25% of the requests are limit orders spread over 5
practice markets, so many users compete for the same rows.

The load generator, the server (JDK 25, 10 database connections) and PostgreSQL 17 in Docker all ran on the
same Windows 11 laptop. The numbers show how the parts compare. They do not predict a hosted server.

| Request | Count | p50 ms | p95 ms | p99 ms | Failed |
|---|---|---|---|---|---|
| GET markets | 3068 | 190 | 309 | 404 | 0 |
| GET markets with search | 1028 | 181 | 302 | 391 | 0 |
| GET order book | 1576 | 142 | 286 | 402 | 0 |
| GET portfolio | 991 | 134 | 222 | 298 | 0 |
| GET leaderboard | 1005 | 93 | 162 | 227 | 0 |
| POST practice order | 2628 | 242 | 424 | 560 | 0 |

10,296 requests, 256 per second, no errors.

**Without load** (one request at a time, p50): cached leaderboard as a guest 1.8 ms, the same with a login
8.0 ms, market list 9.4 ms, portfolio 9.9 ms.

**What limits it.** With 50 requests at once the time is mostly waiting for one of the 10 database
connections. Sessions are stored in the database, which costs about 6 ms per logged-in request. That is the
price for logouts that take effect immediately and logins that survive a restart. The next step would be
sessions in Redis, or caching them for a few seconds.

## Repeat it
Rate limits would stop the test, so raise them for this run only:

```
RATE_LIMIT_SIGNUPS=100000 RATE_LIMIT_REQUESTS=10000000 RATE_LIMIT_TRADES=1000000 bash scripts/run-backend.sh
node scripts/load.mjs 40 50
```
