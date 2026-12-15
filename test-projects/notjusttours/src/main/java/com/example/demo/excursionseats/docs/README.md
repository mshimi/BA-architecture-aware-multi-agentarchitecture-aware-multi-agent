# excursionseats — the excursion seat ledger

One row per fulfilment trip claiming seats on one departure (`excursion_seat_holds`, V14). Fed by
`FulfilmentEvent.TripBooked` (recorded as `HELD`; trip id = primary key, so redelivery no-ops) and
`FulfilmentEvent.TripCancelled` (flips to `RELEASED`, row kept as history). Every actual change publishes
the catalog-owned `SoldSeatsProvider.Changed`, which the catalog's live-projection listener turns into a
`RecalculateUseCase` run — so the materialised card (from-price, sellable dates) bakes availability in.

## Why the interfaces live in the catalog

`fulfilment → catalog` already exists; this module must listen to fulfilment's events, so
`catalog → excursionseats` would close a module cycle. The catalog therefore owns both the read SPI
(`catalog.SoldSeatsProvider`) and the change signal (`SoldSeatsProvider.Changed`); this module implements
and publishes them. The catalog degrades to raw supply when no provider bean is present (`SoldSeats.NONE`).

## Where the counts are subtracted (catalog)

- `ExcursionCommercials.ratesForPeriod` — one `SoldSeats.window(from, to)` fetch per render (one indexed
  query), then per-slot in-memory lookups; a fully sold slot drops off the calendar.
- `ExcursionCommercials.resolveDeparturePricing` — the booking-quote seat check is now
  `pax > (bookable supply − held)`, and `DeparturePricing.seats` carries the remainder.
- The `SoldSeats` window is fetched live on every call, never snapshotted — the assembled aggregate sits in
  the commercials Caffeine cache, and a snapshot would advertise seats a booking claimed hours ago.

## Known gaps / follow-ups

1. ✅ **POOLED day-sharing is real** (2026-09-06, `docs/features/seat-reservation.md`): the catalog splits
   supply by capacity kind and subtracts pooled seats against `SoldSeats.Window.heldOn(date)` — the day sum
   this ledger always answered.
2. **Amendments carry no events yet.** `Origin.Kind.AMENDMENT`/`REPLACEMENT` are modelled in fulfilment but
   no flow creates them; when they do, they must raise `TripBooked` for the replacement and release the
   superseded trip's hold, or the ledger goes stale on amended bookings.
3. **Sold-out slots vanish rather than render "sold out".** The calendar omits a fully sold slot (the
   pre-ledger semantics for unreleased slots); the storefront legend already knows an "Ausgebucht" tone, so
   a `SOLD_OUT` departure status is the natural next step.
4. ✅ **The hard reservation exists** (2026-09-06, `docs/features/seat-reservation.md`): payment initiation
   claims seats under advisory locks (`catalog.SeatReservations`, implemented here — V16
   `excursion_seat_reservations`); active claims count as held in every ledger read; paid orders swap the
   claim for the trip hold in one transaction; failed/expired/superseded orders release; `expiresAt`
   self-cleans the rest. The audit's finding A1 is closed.
5. **`transferseats` sibling.** Sold seats per transfer ride are a separate module by design (different
   addressing: route/vehicle/direction; consumer is the transfers quoting) — planned next.
