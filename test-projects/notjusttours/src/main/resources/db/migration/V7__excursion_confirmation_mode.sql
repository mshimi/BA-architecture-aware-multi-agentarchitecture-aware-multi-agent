-- ON-REQUEST BOOKING, phase 1 (docs/features/on-request-booking.md): the confirmation-mode
-- attribute and its snapshot trail. Every existing row keeps today's behavior (INSTANT).
alter table excursions add column if not exists confirmation_mode varchar(255) not null default 'INSTANT';
alter table excursions add constraint excursions_confirmation_mode_check
    check (confirmation_mode in ('INSTANT', 'ON_REQUEST'));

-- The live card carries the badge fact, like transfer_requirement.
alter table live_excursions add column if not exists confirmation_mode varchar(255) not null default 'INSTANT';
alter table live_excursions add constraint live_excursions_confirmation_mode_check
    check (confirmation_mode in ('INSTANT', 'ON_REQUEST'));

-- Frozen at add-to-cart: the customer buys what they saw, whatever the excursion says later.
alter table cart_items add column if not exists on_request boolean not null default false;
