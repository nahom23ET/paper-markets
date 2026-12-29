-- Null for other categories, and for sports markets until the next sync names their sport.
ALTER TABLE markets ADD COLUMN sport VARCHAR(20);

-- Where the next look through an exchange's long market list continues, shared by all servers.
CREATE TABLE sweep_positions (
    source varchar(16)  PRIMARY KEY,
    cursor varchar(2000) NOT NULL
);

-- Finds the finished markets that nobody traded, which are deleted after a while.
CREATE INDEX markets_resolved_ix ON markets (resolved_at) WHERE status = 'RESOLVED';
