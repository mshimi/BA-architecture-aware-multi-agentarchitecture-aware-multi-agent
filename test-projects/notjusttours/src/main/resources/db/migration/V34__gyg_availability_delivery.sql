-- Durable per-option/per-start delivery state. V25 retired the unrelated V24 table of this name.
create table gyg_availability_pushes (
 environment varchar(32) not null,
 supplier_product_id text not null,
 start_instant timestamptz not null,
 desired jsonb not null,
 sent jsonb,
 pending boolean not null default true,
 attempts integer not null default 0,
 next_attempt_at timestamptz not null default current_timestamp,
 last_error text,
 updated_at timestamptz not null default current_timestamp,
 primary key(environment,supplier_product_id,start_instant)
);
create index ix_gyg_push_due on gyg_availability_pushes(next_attempt_at) where pending;
create table gyg_sandbox_pushes (
 id bigserial primary key, environment varchar(32) not null, product_id text not null,
 payload jsonb not null, recorded_at timestamptz not null default current_timestamp
);
-- Preserve previous local delivery evidence while retiring its foreign key to the change inbox.
insert into gyg_sandbox_pushes(environment,product_id,payload,recorded_at)
 select 'SANDBOX',product_id,payload,recorded_at from gyg_sandbox_notifications;
drop table gyg_sandbox_notifications;
-- Shared rolling request budget survives restarts and repeated/manual scheduler invocations.
create table gyg_push_requests (id bigserial primary key, attempted_at timestamptz not null);
create index ix_gyg_push_requests_time on gyg_push_requests(attempted_at);
