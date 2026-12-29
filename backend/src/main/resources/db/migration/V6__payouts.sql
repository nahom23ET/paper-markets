-- One row per position that was paid out. The unique constraint makes a second payout impossible.
CREATE TABLE payouts (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id      BIGINT         NOT NULL REFERENCES users (id),
    market_id    BIGINT         NOT NULL REFERENCES markets (id),
    outcome      VARCHAR(3)     NOT NULL CHECK (outcome IN ('YES', 'NO')),
    quantity     NUMERIC(18, 2) NOT NULL CHECK (quantity > 0),
    cost         NUMERIC(20, 4) NOT NULL CHECK (cost >= 0),
    payout_price NUMERIC(8, 6)  NOT NULL CHECK (payout_price BETWEEN 0 AND 1),
    amount       NUMERIC(20, 4) NOT NULL CHECK (amount >= 0),
    realized_pnl NUMERIC(20, 4) NOT NULL,
    created_at   TIMESTAMPTZ    NOT NULL,
    CONSTRAINT payouts_once_per_position UNIQUE (user_id, market_id, outcome)
);
CREATE INDEX payouts_user_ix ON payouts (user_id, id DESC);

CREATE TRIGGER payouts_append_only
    BEFORE UPDATE OR DELETE ON payouts
    FOR EACH ROW EXECUTE FUNCTION reject_change();
CREATE TRIGGER payouts_no_truncate
    BEFORE TRUNCATE ON payouts
    FOR EACH STATEMENT EXECUTE FUNCTION reject_change();
