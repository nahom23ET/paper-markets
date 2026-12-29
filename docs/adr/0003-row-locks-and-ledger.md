# 3. Row locks and an append-only ledger

**Decision.** Every credit change locks the account row (`SELECT ... FOR UPDATE`), updates the balance and adds a
ledger entry in the same transaction. Triggers refuse changes to the ledger. Locks are always taken in the same order:
market, accounts by rising id, positions.

**Why.** Two trades of one user at the same moment must not spend the same credits. Optimistic locking would also be
correct, but matching in a busy market would often fail and retry. A fixed order prevents deadlocks. The ledger
explains every balance.

**Price.** Orders in one practice market run one after another. Different markets stay independent, apart from
users who trade in both.
