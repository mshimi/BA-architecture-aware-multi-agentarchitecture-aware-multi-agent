-- The getyourguide module was slimmed to web + gateways only (owner decision 2026-09-07): no entities,
-- no repositories — the portal self-tests answer from hardcoded data and an in-memory store. The four
-- tables V24 created are therefore orphans; nothing reads or writes them any more. V24 itself stays
-- untouched (never edit an applied migration); this migration retires its tables. The certification
-- data they held (3 seeded products, the portal test runs' holds and bookings, outbox entries) is
-- disposable by design — none of it was ever a real NJT booking.
drop table gyg_availability_pushes;
drop table gyg_reservations;
drop table gyg_bookings;
drop table gyg_products;
