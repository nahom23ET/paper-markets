-- Every fill, exactly as it happened. The request is kept, so a repeated key can be compared to it.
CREATE TABLE trades (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id            BIGINT         NOT NULL REFERENCES users (id),
    market_id          BIGINT         NOT NULL REFERENCES markets (id),
    outcome            VARCHAR(3)     NOT NULL CHECK (outcome IN ('YES', 'NO')),
    side               VARCHAR(4)     NOT NULL CHECK (side IN ('BUY', 'SELL')),
    requested_quantity NUMERIC(18, 2) NOT NULL CHECK (requested_quantity > 0),
    limit_price        NUMERIC(8, 6)  NOT NULL CHECK (limit_price > 0 AND limit_price < 1),
    quantity           NUMERIC(18, 2) NOT NULL CHECK (quantity > 0 AND quantity <= requested_quantity),
    price              NUMERIC(8, 6)  NOT NULL CHECK (price > 0 AND price < 1),
    amount             NUMERIC(20, 4) NOT NULL CHECK (amount >= 0),
    realized_pnl       NUMERIC(20, 4),
    idempotency_key    VARCHAR(64)    NOT NULL,
    created_at         TIMESTAMPTZ    NOT NULL,
    CONSTRAINT trades_once_per_key UNIQUE (user_id, idempotency_key),
    CONSTRAINT trades_within_limit CHECK (
        (side = 'BUY' AND price <= limit_price) OR (side = 'SELL' AND price >= limit_price)),
    CONSTRAINT trades_pnl_iff_sell CHECK ((side = 'SELL') = (realized_pnl IS NOT NULL))
);
CREATE INDEX trades_user_ix ON trades (user_id, id DESC);
CREATE INDEX trades_user_market_ix ON trades (user_id, market_id, created_at);
CREATE INDEX trades_market_ix ON trades (market_id);

CREATE TRIGGER trades_append_only
    BEFORE UPDATE OR DELETE ON trades
    FOR EACH ROW EXECUTE FUNCTION reject_change();
CREATE TRIGGER trades_no_truncate
    BEFORE TRUNCATE ON trades
    FOR EACH STATEMENT EXECUTE FUNCTION reject_change();

CREATE TABLE positions (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id      BIGINT         NOT NULL REFERENCES users (id),
    market_id    BIGINT         NOT NULL REFERENCES markets (id),
    outcome      VARCHAR(3)     NOT NULL CHECK (outcome IN ('YES', 'NO')),
    quantity     NUMERIC(18, 2) NOT NULL CHECK (quantity >= 0),
    -- What the shares still held were bought for.
    cost         NUMERIC(20, 4) NOT NULL CHECK (cost >= 0),
    realized_pnl NUMERIC(20, 4) NOT NULL DEFAULT 0,
    CONSTRAINT positions_one_per_outcome UNIQUE (user_id, market_id, outcome),
    CONSTRAINT positions_empty_costs_nothing CHECK (quantity > 0 OR cost = 0)
);
CREATE INDEX positions_open_market_ix ON positions (market_id) WHERE quantity > 0;

-- The one definition of what a position is worth: what it could be sold for right now.
-- When trading has stopped there is no bid, so the last price counts until the result is known.
CREATE VIEW position_values AS
SELECT p.*, m.mark_price, round(p.quantity * m.mark_price, 4) AS value
FROM positions p
JOIN LATERAL (
    SELECT CASE
        WHEN k.status = 'RESOLVED' THEN
            CASE p.outcome WHEN 'YES' THEN k.yes_payout ELSE 1 - k.yes_payout END
        WHEN k.status = 'OPEN' THEN
            COALESCE(CASE p.outcome WHEN 'YES' THEN k.yes_bid ELSE 1 - k.yes_ask END, 0)
        ELSE
            COALESCE(CASE p.outcome WHEN 'YES' THEN k.last_price ELSE 1 - k.last_price END, 0)
        END AS mark_price
    FROM markets k WHERE k.id = p.market_id
) m ON TRUE;
