-- When each background job last started, shared by all servers. Used where servers sleep and start often.
CREATE TABLE job_runs (
    name       varchar(60) PRIMARY KEY,
    started_at timestamptz NOT NULL
);
