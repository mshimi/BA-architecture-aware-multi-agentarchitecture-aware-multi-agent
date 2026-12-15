-- Audit log (docs/features/audit-log.md): the append-only trail of privileged actions — who did what
-- to whom, when. One row per act, written by listeners, never updated or deleted; the dedupe key makes
-- the append idempotent under event redelivery (the unique constraint is the guard, the lookup is only
-- the cheap first look). detail is a flat string map (jsonb) on purpose: no payload family to version,
-- so a row written today deserializes unchanged in five years.
create table audit_entries (
    id uuid not null,
    action varchar(64) not null check ((action in (
        'ADMIN_PROVISIONED','ADMIN_PERMISSIONS_CHANGED','ADMIN_REVOKED',
        'PAYOUT_RECORDED','SUPPLIER_PAYMENT_RECORDED','ADJUSTMENT_ENTERED','ADJUSTMENT_CANCELLED',
        'CREDIT_GRANTED','CREDIT_CASHED_OUT','CREDIT_ACCOUNT_BLOCKED','CREDIT_ACCOUNT_UNBLOCKED',
        'PAYOUT_REQUEST_DECIDED',
        'BOOKING_BLOCKED','BOOKING_REOPENED','MONEY_ADJUSTED','MONEY_OWED',
        'TRIP_CANCELLED','RIDE_CANCELLED'))),
    actor_id uuid,
    target_type varchar(64) not null,
    target_id varchar(255) not null,
    detail jsonb,
    occurred_at timestamp(6) with time zone not null,
    recorded_at timestamp(6) with time zone not null,
    dedupe_key varchar(200) not null,
    primary key (id),
    constraint uq_audit_entries_dedupe unique (dedupe_key)
);

-- The ledger reads newest-first with optional actor/action lenses — each lens ends on occurred_at so the
-- ordered scan stays index-driven under a filter.
create index idx_audit_entries_occurred on audit_entries (occurred_at);
create index idx_audit_entries_actor on audit_entries (actor_id, occurred_at);
create index idx_audit_entries_action on audit_entries (action, occurred_at);
