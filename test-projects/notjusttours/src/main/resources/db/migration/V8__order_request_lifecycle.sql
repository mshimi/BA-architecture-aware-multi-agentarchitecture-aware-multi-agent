-- ON-REQUEST BOOKING, phase 2 (docs/features/on-request-booking.md): the order grows a request branch.
-- Every existing order keeps today's behavior (confirmation_required = false; the new columns stay null).
alter table orders add column if not exists confirmation_required boolean not null default false;
alter table orders add column if not exists answer_until timestamp(6) with time zone;
alter table orders add column if not exists confirmed_until timestamp(6) with time zone;
alter table orders add column if not exists requested_at timestamp(6) with time zone;
alter table orders add column if not exists answered_at timestamp(6) with time zone;
alter table orders add column if not exists answered_by varchar(255);
alter table orders add column if not exists answer_note varchar(1000);

-- The two configurable windows (§9): supplier answer 24h, customer pay-after-yes 48h. Nullable on purpose —
-- the entity reads null as the built-in default, so rows predating the columns need no backfill.
alter table cart_configs add column if not exists request_answer_hours integer;
alter table cart_configs add column if not exists pay_after_confirmation_hours integer;
