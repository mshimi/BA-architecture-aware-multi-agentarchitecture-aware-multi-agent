# Register a new review

_First design doc of the review module — written before the module existed (it has long since shipped;
this file stays as the decision record for its first action)._

**In one sentence:** When a booking is completed, the review module automatically opens an empty review for
that trip — who may write it, which service it was about, and which points to rate — so the customer only
has to fill it in.

## Trigger

**Not a user action.** The trigger is `FulfilmentEvent.TripCompleted` / `FulfilmentEvent.RideCompleted`
from the fulfilment module (admin records the trip / ride as completed). Transfers announce one event per
ride, which is what makes the per-leg review rows below possible.

## What gets created

One review row per reviewable subject — **for an excursion booking that is the booking itself; for a
transfer booking it is each leg/route** (each leg can have a different supplier and vehicle, so each is
rated on its own):

- **booking reference + leg index** — the link back; unique together (leg index empty for excursions).
- **owner id** — only this customer may fill and see it.
- **service id + service kind** — the excursion id or transfer id, and which of the two it is. Stored
  directly on the row so the review module never has to ask the fulfilment module later.
- **the review points to rate** — resolved at creation depending on the service kind (see below) and
  **frozen** on the row as full content snapshots (id, slug, translated label, icon — decided 2026-07-26):
  if an admin renames, repurposes or removes points later, the customer still sees exactly what was asked
  when their review was opened (the same snapshot philosophy as cart/fulfilment).
- **status OPEN** — waits for the customer; becomes SUBMITTED when they send it (separate action,
  designed later).

## How the review points are resolved

- **Excursion** — the points **assigned to that excursion**. The assignment lives in **catalog**
  (admins assign review points per excursion); the point definitions (name, icon, translations) are master
  data in **excursionref** (`ExcursionRefQueries.activeReviewPoints()` exists ✅). The review module reads
  the assignment through a gateway and freezes the point ids.
- **Transfer** — admin-defined **transfer review points** in `transferref`, scoped by route
  (start-place type → target-place type, e.g. `HOTEL→AIRPORT`, or general = all transfers). The review
  module asks `transferReviewPointsForRoute(start, target)` **per leg** — each leg carries the points for
  ITS route, not a union over the booking (an earlier draft said "union"; per-leg won because each leg has
  its own supplier, vehicle and direction, and `RouteRule` is direction-sensitive). ✅ Built 2026-09-06 —
  `OpenTransferReviewUseCase` over `BookingReviewFacts.transferSubject`; see
  `docs/features/transfer-reviews.md`.

## Must not happen

- **Two reviews for one subject** — the Completed event can be delivered twice; the unique index on
  (booking reference, leg index) plus an idempotent listener (row exists → do nothing) protect this.
- **A review without its inputs** — `BookingEvent.Completed` today carries only
  (reference, supplierId, completedOn). It **must first be extended** with owner id, service id and
  service kind (a booking-module task, listed in CompleteBooking.md). The listener should not read the
  booking table across modules to fill the gap.

## Relationship to the existing booking review — decided: option A (replace)

The booking module already has a small inline review: the customer POSTs a 1–5 rating + comment onto the
**booking row** (`ReviewBookingUseCase`, wired, guards: completed + once only) and a `Reviewed` event that
nobody consumes. Options:

- **A) Replace (recommended):** the review module becomes the only review flow — point ratings + overall
  rating + comment live here; the booking endpoint is retired. One concept, one place.
- **B) Keep both:** booking keeps the overall stars, the review module holds the per-point details. Two
  flows to keep consistent — needs a good reason.

## Open questions — all answered 2026-07-26 (consolidated in [ReviewModule plan](../../../../../../../../../../docs/tasks/plans/ReviewModule.md))

- [x] A or B → **A: replace** the booking inline review; it is retired once this module is live.
- [x] ~~Transfer review points: default set, or overall-only?~~ → **Decided:** route-scoped admin-defined
      points in `transferref` — see
      [TransferReviewPoints](../../../../../../../../../../docs/tasks/plans/TransferReviewPoints.md).
- [x] Expiry → **never expires**; an OPEN review stays fillable forever.
- [x] One review per booking → **yes for excursions; for transfers one per leg/route** (different
      suppliers per leg). A split group's two bookings → two reviews stays as-is.
- [x] Moderation → every review also carries a **Not Just Tours platform rating + optional website
      comment**; any **free text must be admin-moderated** before it can be shown, ratings without text
      need no moderation. Public display is double-gated: **customer consent at submit (default NO)** +
      **admin publish toggle** (only consented reviews can be published; ratings count into stats either
      way).
- [x] Storefront → **stats queries** per excursion / supplier / vehicle / website, plus the
      consented-published reviews for the homepage.

---

## Implementation plan — by layer

_Status: ✅ exists · 🔨 to build · ❓ verify first_

### Module skeleton

- 🔨 New top-level `review` module: `package-info.java` (purpose, allowed dependencies), module root for
  the public API. Spring Modulith picks it up automatically — `ModularityTests` must stay green.

### Domain (`review/internal/domain`)

- 🔨 **`Review` aggregate** — id, bookingReference (unique), ownerId, serviceId, serviceKind, the frozen
  review-point ids, status (OPEN → SUBMITTED), createdAt. Fields for the customer's answers stay empty
  until submit.
- 🔨 **Repository port** in the domain package (house convention).

### Application (`review/internal/application`)

- 🔨 **`BookingCompletedListener`** (`@ApplicationModuleListener` on `BookingEvent.Completed`) → delegates
  to a **`RegisterReviewUseCase`**: resolve the points for the service kind, create the row; if a review
  for this booking already exists → no-op (idempotent).

### Cross-module reads (`review/internal/external` gateways)

- ✅ **excursionref** — `ExcursionRefQueries.activeReviewPoints()` exists for the definitions.
- 🔨 **catalog** — a read answering "which review-point ids are assigned to excursion X?" **Verified: does
  not exist yet.** The ids live on the excursion (`reviewPointIds`) but are only exposed through catalog's
  internal web views — add a small public read port (like `iam.UserDirectory` from Phase 5).
- ✅ **transferref** — `transferReviewPointsForRoute(start, target)` shipped, and since 2026-09-06 the
  `TransferRefGateway` has its production caller (`OpenTransferReviewUseCase`).

### Booking module (prerequisite)

- ~~Extend `BookingEvent.Completed` with per-leg route enums for a listener~~ — **dropped**: registration
  went pull-based for transfers exactly as it did for excursions; `BookingReviewFacts.transferSubject`
  answers per leg (index, completed, trip, supplier, route place types), so no event needs widening.

### Infrastructure (`review/internal/infrastructure`)

- 🔨 JPA entity mapping + repository adapter (point ids as a JSON column is fine — ids only). Hibernate
  ddl-auto creates the table; declare the **unique constraint on booking_reference** (the idempotency
  guard) on the entity (`@Table(uniqueConstraints = ...)`) so it reaches the database.

### Web

- **Nothing for this action** — it is event-driven. The customer-facing endpoints ("my open reviews",
  "submit review") and any admin moderation surface are separate actions to design next:
  [customer · SubmitReview](../customer/SubmitReview.md), [admin · ModerateReview](../admin/ModerateReview.md).

### Tests

- 🔨 Listener creates the row from a Completed event; duplicate event → still one row.
- 🔨 Point resolution per service kind (excursion with assigned points; transfer per the decision above).
- 🔨 `ModularityTests` green with the new module and its two gateways.