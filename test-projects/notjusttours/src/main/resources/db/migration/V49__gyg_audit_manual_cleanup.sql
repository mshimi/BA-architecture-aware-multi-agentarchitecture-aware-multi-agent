-- Minimal deletion receipts prevent Pub/Sub redelivery from restoring cleared request bodies.
create table gyg_audit_cleanup_operations (
 id uuid primary key,
 environment varchar(32) not null check (environment in ('PRODUCTION','SANDBOX','CERTIFICATION')),
 from_date date not null,
 till_date date not null check (till_date >= from_date),
 actor_id uuid not null,
 deleted_count bigint not null check (deleted_count >= 0),
 deleted_at timestamptz not null default current_timestamp
);
create table gyg_audit_deleted_events (
 event_id uuid primary key,
 operation_id uuid not null references gyg_audit_cleanup_operations(id)
);
