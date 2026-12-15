# Supplier booking cancellation

- [x] `POST /1/cancel-booking` — saved shared/private cancellation, checked locally on 2026-09-13.

This receives GetYourGuide's instruction to cancel an existing supplier booking. It cancels the local GYG commitment and releases its confirmed capacity. It does not issue a refund or initiate cancellation on GetYourGuide. The contract permits specific already-cancelled, redeemed and past-booking refusals: [GYG supplier endpoint documentation](https://integrator.getyourguide.com/documentation/supplier_endpoints).

## Request and response

```json
{"data":{
  "bookingReference":"NJT-B-saved",
  "gygBookingReference":"GYG-EXAMPLE",
  "productId":"gyg-reserved-option-id"
}}
```

All three references are required. `productId` must be the booked option's supplier ID, not the parent product UUID. No date, party, current price or cancellation text is required. HTTP 200 with `{"data":{}}` acknowledges a successful cancellation.

| Condition | Response |
|---|---|
| First valid cancellation | Empty success |
| Already cancelled, with matching ownership | `BOOKING_ALREADY_CANCELLED`; no further writes |
| Unknown booking in selected environment or mismatched references | `INVALID_BOOKING` |
| Any saved ticket has a redemption timestamp | `BOOKING_REDEEMED`; no capacity released |
| Saved timed departure has started | `BOOKING_IN_PAST`; no capacity released |
| Malformed/missing references | `VALIDATION_FAILURE` |
| Missing/corrupt claim or failed persistence | `INTERNAL_SYSTEM_FAILURE`; transaction rolls back |

Errors use the existing HTTP-200 GYG envelope, without a success body. Existing Basic authentication and server-selected environment apply; a distinct testing root uses Sandbox. Client parameters cannot change that environment.

## Rules and implementation

`CancelOptionBooking` implements UC-15. It resolves the saved booking, locks the frozen inventory pool, locks the booking and then its inventory day. This order serializes cancellation with confirmation, retry and capacity operations. No catalog or current product lookup is needed.

- Ownership is validated before any repeated-cancellation result. A wrong reference cannot cancel another booking or obtain an already-cancelled acknowledgement.
- A first cancellation requires a confirmed claim owned by that exact booking and reservation, in the same frozen inventory bucket. It never releases a sibling's claim.
- Shared passengers return to their common pool across linked options and daily starts. Private bookings return one complete resource at the selected start, restoring availability across sibling packages while keeping other starts intact.
- Booking state, released claim and inventory-change entry commit atomically. Duplicate/concurrent cancellations change inventory once and emit one change entry. Failed booking persistence restores the original confirmed state and claim.
- The original confirmation, price, ticket codes and consumed reservation remain stored. The cancellation timestamp and reason are not overwritten on retries. A cancelled booking cannot be recreated by replaying book.
- A new amendment booking under the same GYG booking reference remains intact when its predecessor is cancelled.
- Cancellation works with paused sales, changed settings or stale/unavailable source data. It does not unpause a pool or recalculate customer refunds or selling prices. A future departure remains cancellable even within the sales lead time.
- Current supported products have exact timed starts. At or after the saved offset-bearing start instant, this implementation returns `BOOKING_IN_PAST`. It does not infer a tour end time. Opening-hour/time-period cancellation is outside the implemented availability model.
- A recorded redeemed ticket blocks cancellation, including partial redemption. The old structural ChannelBookingTerms fields are not a configurable cancellation policy for this endpoint; no free-text policy is interpreted. A redemption workflow is still pending, so this guard only acts on redemption already recorded in the snapshot.

## Verification

78 focused automated tests passed: shared reserve/release/book/cancel PostgreSQL flows (37), private PostgreSQL flows (16), booking-cancellation wire (5), confirmation wire (5), reservation wire (5), reservation-cancellation wire (5), availability wire (3), and module boundaries (2). They include exact start boundaries, cancellation inside sales cutoff, partial redemption, no-write retries after restart/departure, corrupt claim ownership, transaction rollback and concurrent cancellation.

Eight live local API scenarios passed with the actual Docker database: ownership, environment/authentication, concurrent shared cancellation with amendment isolation, repeat/reconfirmation protection, paused sales, invalid input, private departure isolation and cancellation racing a booking replay. All five generated bookings were cancelled through the standard endpoint. The original shared pool settings were restored; history remains persisted.

No database migration or frontend change. Domain objects remain annotation-free and business-module Java imports remain unchanged. Real catalog capacity synchronization and remote availability delivery are still deferred; this is local endpoint verification, not production certification.

The standard availability, reservation, reservation-cancellation, booking and booking-cancellation sequence now uses saved GYG data. [Product discovery, details, pricing categories and add-ons are now implemented](SUPPLIER_PRODUCT_ENDPOINTS.md). Notify and the remaining integration work are unchanged.
