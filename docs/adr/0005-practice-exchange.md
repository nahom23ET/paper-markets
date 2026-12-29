# 5. Practice exchange with separate credits

**Decision.** Each practice market has one order book in Yes prices. Buying No at 0.40 is the same as selling Yes at
0.60. A Yes buyer and a No buyer whose prices add up to 1 create a pair for 1 credit. Two sellers hand a pair back.
Practice credits are separate from the paper-trading credits.

**Why.** With one book, all four kinds of orders meet. Because each pair costs exactly 1 credit and pays exactly 1,
the exchange can always pay, and the tests can check that credits plus open pairs never change.
With shared credits, one person could open extra accounts, lose on purpose to their main account and lead the
leaderboard.

An order that reaches the user's own order is cancelled for its remaining part. Skipping the own order would let it
jump the queue.

**Price.** Two balances need explaining. Books stay empty while few people use the site.
