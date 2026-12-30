# Security review

Reviewed on 2026-12-29 against the OWASP Top 10:2025. This was a review by the author of the code plus
automated scans, not an independent penetration test.

| Risk | What is in place | Proof |
|---|---|---|
| A01 Broken access control | Everything needs a login unless it is on a short allow list. User ids come from the session only. Another user's order answers 404. | `PortfolioIT.nobodySeesSomebodyElse`, `PracticeIT.cancellingGivesTheReservationBack` |
| A02 Security misconfiguration | Strict CSP, HSTS, `nosniff`, no framing, CORS for one origin. Only the health endpoint of Actuator is exposed, without details. Containers do not run as root. | `ApplicationIT` |
| A03 Software supply chain | Lock file, pinned versions, Dependabot, few dependencies. `npm audit` and Trivy (packaged jar) found no known vulnerabilities on the review date. | CI, `.github/dependabot.yml` |
| A04 Cryptographic failures | BCrypt with cost 12. Longer passwords than BCrypt can read are refused, not cut. `Secure` cookies. No secrets in Git, checked by gitleaks before each commit and in CI. | `AuthIT` |
| A05 Injection | Bound parameters everywhere, `LIKE` wildcards escaped, React escapes output, exchange URLs must be https. | `MarketApiIT`, `MarketWriter` |
| A06 Insecure design | Idempotency keys, row locks, database constraints behind every balance, stale quotes refused, no trading once a real market closes. | `TradeIT`, `SettlementIT`, `PracticeIT` |
| A07 Authentication failures | New session id at login, server-side logout, limits per address and per username, the same answer for a wrong name and a wrong password. | `AuthIT`, `RateLimiterTest` |
| A08 Integrity failures | CSRF token on every write, append-only ledger, trades, fills and payouts (enforced by triggers). | `AuthIT` |
| A09 Logging and alerting | One JSON line per request with a request id. Failed logins and trades are logged. No passwords, cookies or query strings. | `RequestLogFilter` |
| A10 Exceptional conditions | One error handler, no internal details in answers, timeouts and circuit breakers around the exchanges, transactions roll back completely. | `GlobalExceptionHandler`, `ResilientHttpTest` |

## Found and fixed during the review
- One visitor could hold all live-price connections and make the server poll thousands of markets. Now 10
  connections per address and 600 watched markets in total.
- Setting the server clock back made an old quote look fresh. Such a quote is now refused.

## Known limits
- Rate limits live in memory, so they reset on restart and count per server.
- There is no email address, so there is no password reset and no email verification.
- Nobody is alerted automatically. The logs have to be read, or connected to a service that does it.
- One person can open several accounts. Practice credits are separate, so this cannot lift a leaderboard rank.
- The demo endpoint is switched off. When `DEMO_ENABLED` is set, it writes about 40 rows without a login, and the ledger cannot be deleted. It is limited per address and
  for all visitors together (`RATE_LIMIT_DEMOS`, 100 a day), so someone could use up the demos for that day.
- Paper trades do not move the real market. A user can take the same shown size again after 10 minutes.

## After the review
- The visitor's address used for rate limits comes from a header that Vercel sets itself. On hosts where the server has its own
  public address, it refuses calls without the proxy's secret instead (`ProxyFilterTest`).
- `/internal/wake` is not routed to the internet, checked live. Calling it more often would change nothing.
- In production the tables live in a private schema that Supabase's own API does not publish.
