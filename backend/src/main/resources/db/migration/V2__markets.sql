CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- One row per real binary market. Prices are in credits per share, always for the Yes side.
CREATE TABLE markets (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    source        VARCHAR(16)   NOT NULL CHECK (source IN ('POLYMARKET', 'KALSHI')),
    external_id   VARCHAR(200)  NOT NULL,
    event_title   VARCHAR(500),
    title         VARCHAR(700)  NOT NULL,
    description   TEXT,
    category      VARCHAR(20)   NOT NULL,
    yes_label     VARCHAR(200)  NOT NULL,
    no_label      VARCHAR(200)  NOT NULL,
    image_url     VARCHAR(1000),
    source_url    VARCHAR(1000),
    yes_token     VARCHAR(200),
    series_ticker VARCHAR(200),
    status        VARCHAR(16)   NOT NULL CHECK (status IN ('OPEN', 'PAUSED', 'CLOSED', 'RESOLVED')),
    yes_bid       NUMERIC(8, 6) CHECK (yes_bid BETWEEN 0 AND 1),
    yes_ask       NUMERIC(8, 6) CHECK (yes_ask BETWEEN 0 AND 1),
    last_price    NUMERIC(8, 6) CHECK (last_price BETWEEN 0 AND 1),
    volume_24h    NUMERIC(20, 2) NOT NULL DEFAULT 0,
    volume_total  NUMERIC(20, 2) NOT NULL DEFAULT 0,
    opened_at     TIMESTAMPTZ,
    closes_at     TIMESTAMPTZ,
    yes_payout    NUMERIC(8, 6) CHECK (yes_payout BETWEEN 0 AND 1),
    resolved_at   TIMESTAMPTZ,
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    synced_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT markets_source_external_uq UNIQUE (source, external_id),
    CONSTRAINT markets_payout_iff_resolved CHECK ((status = 'RESOLVED') = (yes_payout IS NOT NULL))
);

CREATE INDEX markets_open_volume_ix ON markets (volume_24h DESC, id) WHERE status = 'OPEN';
CREATE INDEX markets_open_category_ix ON markets (category, volume_24h DESC, id) WHERE status = 'OPEN';
CREATE INDEX markets_open_synced_ix ON markets (synced_at) WHERE status <> 'RESOLVED';
CREATE INDEX markets_title_trgm_ix ON markets USING gin (lower(title) gin_trgm_ops);
