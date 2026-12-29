-- A practice market copies the question and the result of a real one. Users trade with each other.
CREATE TABLE practice_markets (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    market_id  BIGINT      NOT NULL UNIQUE REFERENCES markets (id),
    status     VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'SETTLED')),
    -- Each pair is one Yes and one No share, backed by exactly 1 credit.
    open_pairs BIGINT      NOT NULL DEFAULT 0 CHECK (open_pairs >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE practice_orders (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    practice_market_id BIGINT        NOT NULL REFERENCES practice_markets (id),
    user_id            BIGINT        NOT NULL REFERENCES users (id),
    outcome            VARCHAR(3)    NOT NULL CHECK (outcome IN ('YES', 'NO')),
    side               VARCHAR(4)    NOT NULL CHECK (side IN ('BUY', 'SELL')),
    price              NUMERIC(4, 2) NOT NULL CHECK (price BETWEEN 0.01 AND 0.99),
    quantity           BIGINT        NOT NULL CHECK (quantity > 0),
    remaining          BIGINT        NOT NULL CHECK (remaining BETWEEN 0 AND quantity),
    status             VARCHAR(10)   NOT NULL CHECK (status IN ('OPEN', 'FILLED', 'CANCELLED')),
    cancel_reason      VARCHAR(20),
    -- The same order from the Yes side, so one book holds both outcomes.
    book_side          VARCHAR(3)    NOT NULL CHECK (book_side IN ('BID', 'ASK')),
    yes_price          NUMERIC(4, 2) NOT NULL,
    idempotency_key    VARCHAR(64)   NOT NULL,
    created_at         TIMESTAMPTZ   NOT NULL,
    CONSTRAINT practice_orders_once_per_key UNIQUE (user_id, idempotency_key),
    CONSTRAINT practice_orders_yes_price CHECK (
        yes_price = CASE outcome WHEN 'YES' THEN price ELSE 1 - price END),
    CONSTRAINT practice_orders_book_side CHECK (
        (book_side = 'BID') = ((outcome = 'YES') = (side = 'BUY'))),
    CONSTRAINT practice_orders_filled CHECK ((status = 'FILLED') = (remaining = 0))
);
CREATE INDEX practice_orders_book_ix
    ON practice_orders (practice_market_id, book_side, yes_price, id) WHERE status = 'OPEN';
CREATE INDEX practice_orders_user_ix ON practice_orders (user_id, id DESC);

CREATE TABLE practice_fills (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    practice_market_id BIGINT        NOT NULL REFERENCES practice_markets (id),
    maker_order_id     BIGINT        NOT NULL REFERENCES practice_orders (id),
    taker_order_id     BIGINT        NOT NULL REFERENCES practice_orders (id),
    kind               VARCHAR(8)    NOT NULL CHECK (kind IN ('TRANSFER', 'MINT', 'BURN')),
    yes_price          NUMERIC(4, 2) NOT NULL CHECK (yes_price BETWEEN 0.01 AND 0.99),
    quantity           BIGINT        NOT NULL CHECK (quantity > 0),
    created_at         TIMESTAMPTZ   NOT NULL,
    CONSTRAINT practice_fills_two_orders CHECK (maker_order_id <> taker_order_id)
);
CREATE INDEX practice_fills_market_ix ON practice_fills (practice_market_id, id DESC);
CREATE TRIGGER practice_fills_append_only
    BEFORE UPDATE OR DELETE ON practice_fills
    FOR EACH ROW EXECUTE FUNCTION reject_change();

CREATE TABLE practice_positions (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id            BIGINT         NOT NULL REFERENCES users (id),
    practice_market_id BIGINT         NOT NULL REFERENCES practice_markets (id),
    outcome            VARCHAR(3)     NOT NULL CHECK (outcome IN ('YES', 'NO')),
    quantity           NUMERIC(18, 2) NOT NULL CHECK (quantity >= 0),
    -- Shares promised to open sell orders.
    reserved           NUMERIC(18, 2) NOT NULL DEFAULT 0,
    cost               NUMERIC(20, 4) NOT NULL CHECK (cost >= 0),
    realized_pnl       NUMERIC(20, 4) NOT NULL DEFAULT 0,
    CONSTRAINT practice_positions_one_per_outcome UNIQUE (user_id, practice_market_id, outcome),
    CONSTRAINT practice_positions_reserved_covered CHECK (reserved >= 0 AND reserved <= quantity)
);
CREATE INDEX practice_positions_market_ix ON practice_positions (practice_market_id) WHERE quantity > 0;
