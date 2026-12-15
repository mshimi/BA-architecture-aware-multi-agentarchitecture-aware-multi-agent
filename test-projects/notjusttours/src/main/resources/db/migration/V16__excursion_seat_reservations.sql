-- The hard seat hold at payment initiation (docs/features/seat-reservation.md): one row per order item
-- while its payment session is open. Counted as held seats wherever the ledger is read; dies by expiry or
-- by the lifecycle listeners (paid → replaced by the trip hold in one transaction; failed/expired orders
-- release). order_item_id is the natural key — an item claims one departure exactly once.
create table excursion_seat_reservations (
    order_item_id uuid not null,
    order_id uuid not null,
    excursion_id uuid not null,
    departure_date date not null,
    time_slot varchar(64) not null,
    seats integer not null,
    expires_at timestamp(6) with time zone not null,
    created_at timestamp(6) with time zone not null,
    primary key (order_item_id)
);

-- The ledger read (per excursion + date range) and the order-level release.
create index idx_seat_reservations_excursion on excursion_seat_reservations (excursion_id, departure_date);
create index idx_seat_reservations_order on excursion_seat_reservations (order_id);
