CREATE TABLE users (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username      VARCHAR(20) NOT NULL CHECK (username ~ '^[A-Za-z0-9_]{3,20}$'),
    password_hash VARCHAR(72) NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
-- "Alice" and "alice" are the same person.
CREATE UNIQUE INDEX users_username_uq ON users (lower(username));

-- MAIN trades real quotes and counts for the leaderboard. PRACTICE is used in the matching engine.
CREATE TABLE accounts (
    id       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id  BIGINT         NOT NULL REFERENCES users (id),
    kind     VARCHAR(10)    NOT NULL CHECK (kind IN ('MAIN', 'PRACTICE')),
    balance  NUMERIC(20, 4) NOT NULL DEFAULT 0,
    reserved NUMERIC(20, 4) NOT NULL DEFAULT 0,
    CONSTRAINT accounts_user_kind_uq UNIQUE (user_id, kind),
    CONSTRAINT accounts_no_overdraft CHECK (balance >= 0),
    CONSTRAINT accounts_reserved_covered CHECK (reserved >= 0 AND reserved <= balance)
);

-- Every credit that ever moved. The balance is always the sum of these rows.
CREATE TABLE ledger_entries (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id    BIGINT         NOT NULL REFERENCES accounts (id),
    type          VARCHAR(24)    NOT NULL,
    amount        NUMERIC(20, 4) NOT NULL CHECK (amount <> 0),
    balance_after NUMERIC(20, 4) NOT NULL CHECK (balance_after >= 0),
    -- What caused the entry, for example "trade:17". Posting the same cause twice is an error.
    reference     VARCHAR(80)    NOT NULL,
    created_at    TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ledger_once_per_cause UNIQUE (account_id, type, reference)
);

CREATE FUNCTION reject_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '% is append-only', TG_TABLE_NAME;
END $$;

CREATE TRIGGER ledger_append_only
    BEFORE UPDATE OR DELETE ON ledger_entries
    FOR EACH ROW EXECUTE FUNCTION reject_change();
CREATE TRIGGER ledger_no_truncate
    BEFORE TRUNCATE ON ledger_entries
    FOR EACH STATEMENT EXECUTE FUNCTION reject_change();
