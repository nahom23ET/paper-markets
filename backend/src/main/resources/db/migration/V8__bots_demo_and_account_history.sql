-- PERSON signed up. BOT trades on the practice exchange only. DEMO is a ready-made example account.
ALTER TABLE users ADD COLUMN kind VARCHAR(10) NOT NULL DEFAULT 'PERSON'
    CHECK (kind IN ('PERSON', 'BOT', 'DEMO'));

-- Only people log in with a password. The hyphen keeps the other names out of their namespace.
ALTER TABLE users ALTER COLUMN password_hash DROP NOT NULL;
ALTER TABLE users ADD CONSTRAINT users_password_iff_person
    CHECK ((kind = 'PERSON') = (password_hash IS NOT NULL));
ALTER TABLE users DROP CONSTRAINT users_username_check;
ALTER TABLE users ADD CONSTRAINT users_username_check CHECK (
    username ~ CASE kind WHEN 'PERSON' THEN '^[A-Za-z0-9_]{3,20}$' ELSE '^[a-z]+-[a-z0-9]+$' END);

-- What an account was worth at some moment. Old rows are thinned out, so this is not append-only.
CREATE TABLE account_snapshots (
    user_id  BIGINT         NOT NULL REFERENCES users (id),
    taken_at TIMESTAMPTZ    NOT NULL,
    value    NUMERIC(20, 4) NOT NULL CHECK (value >= 0),
    PRIMARY KEY (user_id, taken_at)
);
CREATE INDEX account_snapshots_time_ix ON account_snapshots (taken_at);
