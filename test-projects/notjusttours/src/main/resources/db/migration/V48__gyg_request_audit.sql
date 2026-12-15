-- GYG owns its inbound HTTP history. No FK/dependency on the admin audit or event registry tables.
create table gyg_request_audit (
 id uuid primary key,
 occurred_at timestamptz not null,
 recorded_at timestamptz not null default current_timestamp,
 environment varchar(32) not null check (environment in ('PRODUCTION','SANDBOX','CERTIFICATION')),
 method varchar(32) not null,
 endpoint varchar(255) not null,
 http_status integer not null,
 error_code varchar(80),
 unhandled_failure boolean not null,
 duration_nanos bigint not null check (duration_nanos >= 0),
 product_id varchar(160),
 booking_reference varchar(160),
 gyg_booking_reference varchar(160),
 reservation_reference varchar(160),
 event jsonb not null check (event->>'schemaVersion' = '1')
);
create index ix_gyg_audit_time on gyg_request_audit(occurred_at desc, id desc);
create index ix_gyg_audit_environment_time on gyg_request_audit(environment, occurred_at desc, id desc);
create index ix_gyg_audit_product_time on gyg_request_audit(product_id, occurred_at desc);
create index ix_gyg_audit_booking on gyg_request_audit(booking_reference) where booking_reference is not null;
create index ix_gyg_audit_gyg_booking on gyg_request_audit(gyg_booking_reference) where gyg_booking_reference is not null;
create index ix_gyg_audit_reservation on gyg_request_audit(reservation_reference) where reservation_reference is not null;
