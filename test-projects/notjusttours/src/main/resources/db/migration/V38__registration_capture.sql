create table registration_capture (
    singleton boolean primary key default true check (singleton),
    capture_id uuid,
    started_at timestamptz not null default 'epoch',
    expires_at timestamptz not null default 'epoch',
    started_by uuid,
    check (expires_at <= started_at + interval '15 minutes'),
    check (capture_id is not null or expires_at = 'epoch')
);

insert into registration_capture (singleton) values (true);

-- Append-only application history; no endpoint updates or deletes these events.
create table registration_capture_events (
    id uuid primary key,
    capture_id uuid not null,
    action varchar(10) not null check (action in ('STARTED', 'STOPPED')),
    actor_id uuid not null,
    occurred_at timestamptz not null default clock_timestamp(),
    expires_at timestamptz not null
);

create index ix_registration_capture_events_time
    on registration_capture_events (occurred_at desc);

-- Raw technical evidence is kept separately from the 90-day hashed evidence.
create table registration_attempt_details (
    attempt_id uuid primary key references registration_attempts(id) on delete cascade,
    capture_id uuid not null,
    captured_at timestamptz not null,
    client_ip varchar(45),
    user_agent varchar(512) not null,
    accept_language varchar(256) not null
);

create index ix_registration_attempt_details_time
    on registration_attempt_details (captured_at);
