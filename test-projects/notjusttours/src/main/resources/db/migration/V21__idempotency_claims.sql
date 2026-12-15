-- Idempotency claims (docs/features/idempotency-keys.md): where a money-moving POST has no domain-natural
-- key, its use case claims the client's Idempotency-Key here inside its own transaction — a rollback
-- releases the key, a repeat of a succeeded command bounces off the unique constraint as 409. Permanent
-- rows, no TTL: one UUID per admin/desk action is trivial volume.
create table idempotency_claims (
    id uuid not null,
    scope varchar(100) not null,
    claim_key varchar(200) not null,
    actor_id uuid,
    claimed_at timestamp(6) with time zone not null,
    primary key (id),
    constraint uq_idempotency_claims unique (scope, claim_key)
);
