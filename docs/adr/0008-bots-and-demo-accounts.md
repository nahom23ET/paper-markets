# 8. Practice bots and demo accounts

**Status.** Accepted for the bots. Demo accounts are switched off since 2026-12-30 (`DEMO_ENABLED`): visitors can look
around freely, and create an account to trade.

**Problem.** A new visitor saw an empty practice exchange, an empty portfolio and an empty analytics page.

**Decision: bots follow the same rules as people.** Five bots keep three price levels on each side of the real price,
at least two cents apart. They have normal practice accounts with 10,000 credits and place orders through the same
service as everybody, so every invariant of the matching engine still holds. Prices that only bots offer are marked in
the order book. A bot stops adding to one side at about 500 shares, and stops completely when its credits run out.

**Decision: every demo visitor gets an account of their own.** Its past is replayed through the ledger, so it adds up
like any other account. Markets, prices and results are real. The trades themselves are examples that we picked with
the results known, and the portfolio page says so. A shared account would let one visitor spoil it for the next.

**Consequences.**
- Bots and demos have no password, so nobody can log in to them, and they never appear on the leaderboard.
- Trades, payouts and the ledger are append-only, so old demo accounts stay in the database. That is why there is a
  daily limit for all visitors together, besides the limit per address.
- Bots can lose their credits to skilled users. There is no refill, because every credit must come from a sign-up.
