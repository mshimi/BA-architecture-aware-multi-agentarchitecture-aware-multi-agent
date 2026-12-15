-- Shared request budgets survive backend restarts and span all instances.
-- subject_hash is a purpose-specific HMAC; never store raw IPs or emails here.
create table shared_rate_limits (
    policy varchar(64) not null,
    subject_hash varchar(64) not null,
    request_limit integer not null check (request_limit between 1 and 1000000),
    window_seconds integer not null check (window_seconds between 1 and 86400),
    used bigint not null check (used > 0),
    reset_at timestamptz not null,
    primary key (policy, subject_hash, request_limit, window_seconds),
    check (subject_hash ~ '^[0-9a-f]{64}$')
);

create index ix_shared_rate_limits_expiry
    on shared_rate_limits(reset_at);
