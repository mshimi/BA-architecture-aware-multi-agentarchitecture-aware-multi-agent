-- Basic registration evidence. No passwords, tokens, request bodies, raw emails or raw IPs.
-- Verification state is the state at registration, not the account's current state.
create table registration_attempts (
    id uuid primary key,
    occurred_at timestamptz not null,
    duration_ms bigint not null check (duration_ms >= 0),
    http_status integer not null check (http_status between 100 and 599),
    outcome varchar(20) not null check (outcome in
        ('CREATED', 'RATE_LIMITED', 'REJECTED', 'INVALID', 'ERROR', 'OTHER')),
    ip_hash varchar(64) check (ip_hash ~ '^[0-9a-f]{64}$'),
    client_hash varchar(64) check (client_hash ~ '^[0-9a-f]{64}$'),
    email_hash varchar(64) check (email_hash ~ '^[0-9a-f]{64}$'),
    user_id uuid,
    verification_required boolean,
    honeypot_filled boolean
);

create index ix_registration_attempts_time on registration_attempts(occurred_at desc);
create index ix_registration_attempts_ip
    on registration_attempts(ip_hash, occurred_at desc) where ip_hash is not null;
create index ix_registration_attempts_client
    on registration_attempts(client_hash, occurred_at desc) where client_hash is not null;
create index ix_registration_attempts_email
    on registration_attempts(email_hash, occurred_at desc) where email_hash is not null;
