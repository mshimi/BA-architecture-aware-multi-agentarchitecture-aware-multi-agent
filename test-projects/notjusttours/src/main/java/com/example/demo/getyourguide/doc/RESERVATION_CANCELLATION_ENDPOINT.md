# Supplier reservation cancellation

- [x] `POST /1/cancel-reservation` — implemented with saved GYG reservations and checked locally on 2026-09-13.

The endpoint releases an unconfirmed reservation and its inventory claim. It works for shared passengers and private groups. The request identifies the saved hold, so no product ID, date, party or current selling price is needed.

```json
{
  "data": {
    "reservationReference": "NJT-R-example",
    "gygBookingReference": "GYG-EXAMPLE"
  }
}
```

Success is HTTP 200 with `{"data":{}}`. The optional `gygActivityReference`, when supplied, must match the saved reference. Omitting it is supported; the required GYG booking reference must always match an existing reservation.

## Rules

- Uses the same Basic authentication and server-selected environment as availability/reserve. A distinct testing root selects Sandbox; query parameters cannot change the environment.
- Locates the reservation by its supplier reference in that environment, locks its frozen pool, then locks the reservation and inventory. It never resolves current catalog data or current option configuration.
- Releases only the saved claim. Other reservations, sibling allocations and independent departure buckets remain intact. Shared balances become available to all linked options; a private release restores one complete resource at the selected start.
- Changes the reservation state, inventory claim and inventory-change entry in one transaction. A failure rolls everything back.
- A repeated cancellation of a released/expired reservation is successful without further writes or notifications. Ownership is still checked on retries.
- A previously unseen reference is acknowledged as a no-op, preserving the existing endpoint behavior. A reference in another environment is not looked up or modified and also produces a no-op in the requested environment.
- An expired but not yet cleaned-up hold becomes `EXPIRED`; its claim is released. Expired claims already stop consuming capacity, so this cannot increase capacity beyond the saved pool limits or free another hold's seats.
- Cancellation remains possible when prices change, the pool is paused, source data is unavailable or the option's schedule changes. It does not resume a paused pool.
- An already consumed reservation is rejected: use booking cancellation. A confirmed or mismatched claim cannot be released through this endpoint. Pool locking serializes cancellation with booking confirmation and expiry.
- A cancelled reservation remains stored for history. Re-reserving may create a new reference; cancelling the old reference cannot release the new hold.

Missing/malformed references return `VALIDATION_FAILURE`; mismatched ownership and consumed reservations return `INVALID_RESERVATION`, the code the contract lists for this call. Missing/corrupt inventory or an unexpected persistence failure returns `INTERNAL_SYSTEM_FAILURE`; failed cancellations keep the hold.

`ReleaseOptionReservation` implements UC-13. The existing domain repositories and claim operations are reused, with no database migration, frontend change, catalog mutation or business-module Java import. Domain code remains annotation-free.

## Verification

51 focused tests passed: shared reservation/cancellation PostgreSQL flows (18), private PostgreSQL flows (14), cancellation wire contract (5), reserve wire regression (5), availability wire regression (3), remaining legacy booking regression (4), and module dependency checks (2).

Tests cover repeat/no-write behavior, expiry, ownership and optional activity references, environment isolation, changed pricing/schedule/source readiness, concurrent cancellations, cancellation versus real private booking confirmation, protection of confirmed claims, and rollback after claim release if reservation persistence fails.

Eight live local API scenarios passed against the Docker database: wrong ownership, environment/authentication, concurrent cancellation, repeat/no-write behavior, old-versus-new reservation identity, paused sales, unknown/malformed requests, and private resource/departure isolation. Temporary holds were released through the standard endpoint and the shared pool's original settings restored. History remains persisted.

**Update: [standard booking is now implemented and locally checked](BOOKING_ENDPOINT.md).** [Standard booking cancellation is also implemented](BOOKING_CANCELLATION_ENDPOINT.md). Live source capacity gateways and remote availability notification delivery remain simulated/deferred as previously agreed; this checked endpoint does not complete production integration.

References: [GYG reservation cancellation request/response](https://integrator.getyourguide.com/documentation/supplier_endpoints), [GYG error-code applicability](https://integrator.getyourguide.com/documentation/overview).
