# GetYourGuide domain — use cases for discussion

Date: 2026-09-07  
Status: Proposed behavior; no use cases or domain behavior implemented by this document.  
Related design: [Domain structure](domain-structure.md)  
Current implementation: [Domain scaffold](../internal/domain/README.md)

## 1. Scope and how to read this document

The domain has annotation-free aggregate/entity structures, value objects and repository ports, with JDBC persistence adapters. The 22 application use cases have interfaces; their handlers and domain business behavior remain to be implemented. This document is the behavioral discussion baseline. The newer [admin stories](ADMIN_USER_STORIES.md) and [action endpoint plan](ADMIN_ACTION_ENDPOINTS_PLAN.md) refine admin creation, copying and source-inheritance requirements.

The central admin workflow is:

```text
Create draft product
  -> add options backed by existing excursions
  -> configure pickup, starting times, ticket categories, retail prices, and inventory
  -> review readiness and preview the offer
  -> enable locally and connect the matching option on GetYourGuide
  -> answer availability and accept reservations/bookings
```

Local product setup and remote GetYourGuide publication are different operations. An admin action in our module must never report remote publication unless that remote operation has actually succeeded.

### Established requirements

- A product owns its options; options may reference the same or different source excursions.
- Each option identifies one source excursion configuration.
- One option can expose several starting times on an operating day under the same supplier product ID.
- A reservation selects one dated occurrence; it does not reserve the entire option or day.
- Source references use `excursionId`, never the replaceable `LiveExcursion` row ID.
- The existing catalog aggregates stay unchanged.
- Both retail pricing modes are supported, selected explicitly per option: admin-managed complete GYG retail prices, or source costs plus selected transfer and a channel markup. This was confirmed during the use-case discussion on 2026-09-07.

### Proposed assumptions, not settled business decisions

- Dedicated GYG inventory allotments, separate from storefront booking capacity.
- Storefront visibility determines source eligibility, matching the current gateway.
- Channel bookings remain operationally separate from NotJustTours fulfilment.
- The detailed calculated-price formula, tier support, and external price-reconciliation rules still need to be agreed; support for both pricing modes is settled.

## 2. Actors and responsibility boundaries

| Actor | Responsibility |
|---|---|
| Administrator | Authors products/options, configures allotments, reviews readiness, and controls local sales. |
| GetYourGuide | Requests product information and availability, reserves, confirms, cancels, and sends supported notifications. |
| Channel operations user | Inspects commitments and pickup details, and records redemption if that workflow is enabled. |
| System process | Expires holds, refreshes source-derived views, and retries outbound notifications. |

An application use case coordinates authorization, repositories, source gateways, transactions, and clocks. Aggregate methods enforce state transitions and local invariants. Value objects validate their own shape. A query computes or returns information without mutating aggregates.

For example, `ConfigureOption` is an application command. It loads `GygProduct`, gets source facts, calls a product method that replaces a validated option configuration, and saves the product. `GygOption` is not saved through an independent repository.

## 3. Three different checks

Do not combine these into a single boolean called `ready`:

| Check | Question |
|---|---|
| Configuration readiness | Is the option coherent and complete enough to offer? |
| Source/channel eligibility | Are the product, option, source excursion, environment, and connection currently allowed to sell? |
| Departure sellability | Can this particular party book this exact start now, at a valid price and within capacity/cutoff? |

A correctly configured option can have no departures today. A sold-out departure does not make the option's configuration invalid. A disabled option may still have an unexpired reservation that must be honored.

## 4. Administrator use cases

### UC-01 — Create draft product

**Goal:** Start a local channel activity without duplicating an excursion.

**Input:** Environment, optional initial title/content, admin identity, client command key.

**Flow:** Generate a local product ID, initialize `DRAFT`, record audit, and save with no options. Drafts may be incomplete. The environment is fixed for this product; certification data cannot be promoted by changing this field.

**Result:** Product ID and draft view. No remote activity is created, no inventory allocated, and nothing is offered for sale.

**Retry:** Reusing a client command key returns the original result for the same request; conflicting reuse is rejected. This is application-level duplicate-create protection.

### UC-02 — Edit product content

**Input:** Product ID, expected version, channel title/description/media selection.

**Flow:** Load the product, reject archived products, replace channel-authored content, and record audit. Source excursion content is not overwritten. Do not automatically merge descriptions from multiple source excursions.

**Result:** Updated version and readiness report.

**Discussion:** For an enabled product, reject a content edit that would make required content incomplete; alternatively require the administrator to disable first. This avoids silently taking an entire activity off sale as a side effect of an edit.

### UC-03 — Add draft option

**Input:** Product ID, expected version, option title, source excursion UUID.

**Flow:** Verify the source exists through a gateway, create an owned option with its own local ID and stable supplier product ID, attach the excursion mapping, and start in `DRAFT`. Attendance, pricing, and the other settings can be completed afterward.

**Result:** Option ID, supplier product ID, and missing-configuration report.

**Rules:** The product must not be archived. Several options may reference one excursion. Adding another starting time never requires another option identity.

The concrete representation of incomplete draft configuration must be decided when implementing constructors: an absent configuration or a dedicated draft configuration is preferable to pretending an incomplete option is ready.

### UC-04 — Configure or revise an option

**Input:** Product/option IDs, expected product version, and the desired attendance, language, schedule, ticketing, retail pricing, inventory binding, eligibility policy, and booking terms.

**Flow:**

1. Load the owning product and selected option.
2. Resolve the source facts needed to validate the requested configuration.
3. Construct valid value objects; validate cross-field consistency through the aggregate/application boundary.
4. Replace the configuration atomically and increment `configurationRevision` only for a real change.
5. Save and return the new configuration and readiness result.

**Attendance rules:** Meeting-point attendance must be allowed by the source. A pickup zone group must identify supported source areas/transfer rules that can honor one advertised commercial promise. Hotel text never selects the priced pickup zone.

**Schedule rules:** Inherit source departures or restrict them to selected start times and optional date windows. A restriction filters the source calendar; it cannot create unsupported departures. Validate a time against applicable source schedules, not merely today's calendar.

**Ticketing rules:** Validate individual/group shape, age bands, participant limits, and deterministic category-to-source fare mapping. A structurally valid enum value is not necessarily a valid purchasable category.

**Pricing rules:** Complete GYG retail prices include the selected attendance configuration. Currency, rounding, category coverage, and private-group interpretation must be explicit. Each option selects exactly one of the two supported modes:

| Mode | Administrator configures | Price resolution |
|---|---|---|
| `Managed` | Channel currency and complete category/group retail prices, including pickup; tiers where supported | Use the configured GYG price table. Do not add transfer or markup a second time. |
| `FromSource` | Channel currency, GYG markup, and rounding policy | Resolve source excursion costs plus the selected transfer for the dated party, then apply the agreed channel calculation. Do not copy the storefront retail price and mark it up again. |

Different options in one product can use different modes. There is no silent fallback between modes when source pricing fails. Such a failure prevents a valid quote and is reported distinctly from a genuine sellout.

Changing mode is an explicit option revision for future quotes/reservations. Existing holds and bookings retain their original mode and resolved price snapshot. The precise formula, exchange-rate handling, participant tiers, and matching of supplied booking prices remain detailed design decisions; supporting both modes does not settle those rules by itself.

**Edit safety:** Sold snapshots never change. Material changes to the excursion or attendance promise of a connected/used option require a new option identity. Ordinary future schedule or price edits retain identity and create a new revision. Changes that invalidate an enabled option are rejected unless it is explicitly disabled first.

The UI may expose separate attendance, schedule, and pricing forms. They are focused commands against this same aggregate boundary, not independent option repositories.

### UC-05 — Configure inventory allotment

**Input:** Environment, pool ID, activity date(s), time zone, capacity unit, and per-departure or day-pooled quantities.

**Flow:** Create or update `GygInventoryDay` through its capacity behavior. For existing days, load active/confirmed claims before accepting a reduction. Options can bind to the same pool without copying its capacity.

**Result:** Allotment and remaining-capacity view for each affected day.

**Rules:** Reject negative quantities, incompatible units, and reductions below commitments. Time-slot keys refer to the underlying departure/resource, not simply the displayed pickup time. The proposed allotment is GYG-specific; no storefront seats are reserved by this use case.

**Batch behavior:** A single-day command is atomic. A date-range administration action returns per-day outcomes instead of silently implying that a long multi-day batch is all-or-nothing.

**Design gap to discuss:** `InventoryBinding` currently holds a pool UUID, but there is no pool-definition catalog. We need a reliable way for admins to create/select pools and ensure options sharing a pool agree on units and resource meaning. Decide whether a small pool definition is needed before implementing this workflow; this document does not silently add another aggregate.

### UC-06 — Inspect readiness and preview an option

**Input:** Product/option IDs; optionally a date range and sample participants.

**Result:** Separate configuration issues, source/channel eligibility, and dated sellable occurrences. Each occurrence shows its local start/offset, complete retail prices, cutoff, capacity unit, and vacancies.

**Rules:** Read-only; no holds, tickets, or bookings. A preview may show an unpublished draft to the admin without exposing it through the Supplier API. Do not hide the reason when a configured start is unavailable.

### UC-07 — Record remote activity and option links

**Input:** Local product/option IDs, remote activity/option IDs, expected version, admin identity.

**Flow:** Validate uniqueness in the environment/account namespace and record the remote references and linking audit. Verify remote ownership where a supported remote lookup exists; otherwise label the link as administrator-supplied rather than remotely verified.

**Result:** Connection view. This does not publish or reactivate the remote listing.

**Onboarding nuance:** A remote option ID may not yet be known when GYG queries our supplier product list or tests an option. Do not make recording that ID a universal prerequisite for answering discovery/certification requests. Define endpoint eligibility separately from local sales eligibility.

### UC-08 — Enable option/product for local sales

**Input:** Product/option IDs and expected version.

**Flow:** Check configuration readiness and the applicable source/channel policy. Enable an option's local intent; enable a product only with at least one ready enabled option. Effective new-sales permission requires both parent and child to be enabled.

**Result:** Local state and effective eligibility report, clearly separate from remote publication state.

**Rules:** No need for every operating date to have inventory immediately. Actual availability still evaluates each occurrence. An option may remain enabled while a particular day is sold out. An archived option/product cannot be enabled.

### UC-09 — Disable or archive option/product

**Input:** Target IDs, expected version, operation, reason, admin identity.

**Flow:** Disable stops new reservations and updates availability eligibility. Archive retains references/history and prevents further ordinary editing. Product-level disablement gates all child options without rewriting each child's desired state.

**Result:** Updated local state and availability-change notification work where applicable.

**Rules:** Neither action cancels confirmed bookings nor silently releases existing holds. Existing reservation confirmation and booking cancellation remain addressable. The product cannot be deleted while referenced by commitments. Remote deactivation/reactivation is a different workflow.

## 5. GetYourGuide-facing queries and commands

### UC-10 — Discover supplier products and product configuration

**Implemented and locally checked 2026-09-13:** [supplier product endpoints](SUPPLIER_PRODUCT_ENDPOINTS.md). Configured Sandbox drafts are discoverable; enabled lifecycle is required elsewhere. Internal keyset pagination returns option identities. Category reference prices come from one earliest fresh upcoming prepared departure; actual dated prices remain in availability. Add-ons are empty for valid configured options.

Return eligible option-level supplier product IDs and the metadata required by the selected GYG endpoint. The local parent product is not the API `productId`. Product list/detail/category response mapping belongs in the web adapter.

Discovery rules may include prepared onboarding options, while reservation rules require effective sales eligibility. Do not expose incomplete drafts or data from another environment by default.

### UC-11 — Query availability and retail prices

- [x] Implemented and locally checked on 2026-09-13. [Scope, preparation and remaining source integration](AVAILABILITY_ENDPOINT.md).

**Input:** Supplier product ID and inclusive date/time range.

**Flow:** Resolve the option; load relevant source departures; apply schedule selection; determine eligibility and priceability; read live channel capacity including unexpired claims; return one occurrence per start time.

**Result example:** The same `cairo-grand-hurghada` ID has entries for 02:00 and 03:00 on one day, each with its own offset-bearing date/time, price, cutoff, and vacancies. The times are illustrative.

**Rules:** Querying does not allocate inventory. Preserve shared pool semantics across options and starts. A sold-out occurrence is represented according to the GYG availability contract; wire handling of unavailable/unknown products belongs to the adapter. Aggregated vacancies and per-category vacancies are alternative response strategies, not independently additive capacity.

### UC-12 — Reserve a selected departure

- [x] Implemented and locally checked on 2026-09-13. [Reservation scope, retries and remaining integration](RESERVATION_ENDPOINT.md).

**Input:** Supplier product ID, exact dated start, participant/group configuration, and GYG references.

**Flow:**

1. Resolve the option and validate request identity, source mapping, participant categories, and selected occurrence.
2. Resolve the retail-price basis and booking terms to promise.
3. Obtain the inventory-day lock and a committing eligibility/version check for the option.
4. Account for expired claims and re-read remaining capacity.
5. Claim capacity and save `GygReservation` with immutable option/occurrence/price snapshots in one local transaction.
6. Return the supplier reservation reference and expiration.

**Proposed hold duration:** 60 minutes, subject to the GYG minimum of 15 minutes.

**Failure outcomes:** Unknown option, invalid participants, unsupported occurrence, closed/cutoff departure, unavailable price, insufficient capacity, conflicting retry, or concurrent configuration change. These are business outcomes, not a commitment to particular wire error names.

**Retries:** A duplicate supported request must not create another hold. GYG booking reference alone is insufficient because amendments reuse it. Final fingerprint/retry rules require contract review before implementation; do not collapse distinct legitimate requests merely because they share that reference.

### UC-13 — Release a reservation

- [x] Implemented and locally checked on 2026-09-13. [Cancellation rules and verification](RESERVATION_CANCELLATION_ENDPOINT.md).

**Input:** Supplier reservation reference plus the GYG ownership/reference fields required by the request.

**Flow:** Lock/load the reservation and inventory consistently; release a live hold and its claim once; persist together. An expired/released hold does not consume capacity again.

**Rules:** Never release a confirmed booking by treating its consumed reservation as cancellable. Validate reference ownership. A repeated local release can be harmless while the adapter still returns the protocol-specific response required for that situation.

### UC-14 — Confirm booking from a reservation

**Input:** Reservation/product references, GYG references, occurrence, participants, supplied retail prices/currency, and traveler/pickup details.

**Flow:**

1. Check whether this reservation already has a booking. Validate the retried request before returning the existing booking/tickets.
2. Lock the reservation and inventory using the same global ordering as other capacity commands.
3. Validate the unconsumed, unexpired hold and the incoming request against its snapshot.
4. Require exact currency and category-price agreement with the frozen reservation quote, preserving the private-flow policy. Promotion/tolerance reconciliation is separate future work.
5. Create `GygBooking` and stable tickets, consume the reservation, and convert its inventory claim to confirmed in one transaction.
6. Return the same supplier booking reference and ticket values on a valid retry.

**Rules:** Do not reprice from the option's latest revision or reapply the ordinary sales cutoff to an unexpired promised hold. A new reservation under a known GYG booking reference may create another booking. No platform payment, voucher, or fulfilment record is implicitly created.

### UC-15 - Cancel a booking

**Implemented and locally checked 2026-09-13:** [booking cancellation](BOOKING_CANCELLATION_ENDPOINT.md).

**Input:** Supplier booking reference, booked option supplier ID and GYG booking reference.

**Flow:** Lock the saved pool, booking and inventory. Validate ownership, recorded redemption and exact saved departure. Cancel the booking, release its confirmed claim and enqueue the inventory change atomically.

**Rules:** Repeats preserve history and do not write; the adapter returns BOOKING_ALREADY_CANCELLED. Unknown/mismatched bookings, redeemed tickets and already-started departures return distinct protocol errors. No current catalog policy, sales cutoff, pricing or refund calculation is used. Other amendment bookings and departure buckets remain intact. See the delivery document for tested rules and remaining integration work.

### UC-16 — Handle booking amendment flow

This is orchestration of existing operations, not an in-place overwrite of the sold booking:

```text
New reservation under the same GYG booking reference
  -> new booking with its own supplier booking reference
  -> cancellation of the previous supplier booking reference
```

The previous booking retains its original snapshots and consumes capacity until cancelled. Do not release old capacity speculatively. A new amendment may temporarily require additional capacity; any alternative treatment needs an explicit contract and inventory decision.

## 6. Operations and system use cases

| ID | Use case | Outcome and boundary |
|---|---|---|
| UC-17 | Inspect bookings and holds | Read-only views by supplier/remote reference, option, departure, state, and expiry. Clearly identify environment and source excursion. |
| UC-18 | Expire holds | Mark eligible reservations/claims expired consistently; never expire a consumed hold. Availability calculations already exclude expired holds even if cleanup is delayed. |
| UC-19 | Handle remote deactivation | Resolve supplied option/product references, record remote deactivation, block new sales, preserve existing commitments, and expose the reason to admins. |
| UC-20 | Request remote reactivation | Validate local readiness, invoke the outbound operation, and record confirmed outcome. Local enablement alone is not remote reactivation; retain uncertainty on timeouts and reconcile it. |
| UC-21 | Refresh eligibility and push availability | Re-evaluate affected occurrences, including source changes and time-based changes; coalesce and retry durable outbound notifications according to the GYG contract. |
| UC-22 | Record ticket redemption | Optional later phase: update redemption once, reject incompatible booking states, and notify GYG if configured. Outbound notification retry does not create a second redemption. |

The existing gateway has no in-process source-change feed. Under strict module isolation, UC-21 needs a bounded polling/reconciliation approach unless a supported public feed becomes available. Notification attempts and transport retry state belong to application/infrastructure, not the product aggregate.

Local outbound-event scheduling must be committed with the originating change. Network delivery happens afterward and is retryable. Do not call the remote API while holding inventory database locks.

## 7. Aggregate ownership and consistency

| Operation | Owning aggregate(s) |
|---|---|
| Product content, options, configuration, links, local enablement | `GygProduct` |
| Configure day allotment | `GygInventoryDay` |
| Reserve/release/expire | `GygReservation` + `GygInventoryDay` |
| Confirm | `GygReservation` + `GygInventoryDay` + `GygBooking` |
| Cancel booking | `GygBooking` + `GygInventoryDay` |
| Redeem ticket | `GygBooking` |

Capacity-changing multi-aggregate operations deliberately share one local transaction. This is the design's explicit consistency exception; eventual event delivery must not be responsible for the first capacity claim or its release.

Use deterministic lock ordering, unique booking-per-reservation constraints, version checks, and environment-scoped identity. A failed operation leaves neither an orphan hold nor a booking without its inventory commitment.

Aggregate transitions should receive the time and facts they require. No domain method performs HTTP calls, fetches source entities, or reads the system clock on its own.

## 8. Behavioral acceptance examples for the next implementation phase

These are discussion scenarios, not tests already written or passed:

1. Create a product with no options: it remains a draft and cannot be enabled.
2. Add two options referencing the same excursion with different pickup configurations: both remain distinguishable by supplier product ID.
3. One option offers 02:00 and 03:00: both availability entries share its supplier product ID; booking 02:00 preserves that exact occurrence.
4. Configure a start absent from the source schedule: readiness rejects it rather than generating a fictional departure.
5. Two pickup options share a pool of ten persons: a three-person hold through either leaves seven for both.
6. Two independent departure buckets each have ten persons: holding three at 02:00 does not reduce 03:00.
7. Two concurrent reservations compete for the last seat: at most one succeeds.
8. Confirm a reservation twice: one booking, one capacity commitment, identical returned ticket codes for a valid retry.
9. Revise an option after a hold: confirmation still uses the held snapshot.
10. Disable a product with an unexpired hold: reject new reservations, but preserve valid hold confirmation and booking cancellation.
11. Amend a booking: new reservation and booking may share the old GYG reference while retaining different supplier booking references.
12. An expiry job is delayed: expired holds are excluded from availability and cannot be confirmed.
13. Replacing a `LiveExcursion` row does not break the source excursion mapping.
14. A source/API outage is reported as an operational failure, not silently treated as a real sellout followed by a zero-availability push.
15. Certification references cannot operate on production commitments.

## 9. Suggested implementation order

1. Agree the product/option authoring workflow and incomplete-draft representation: UC-01 through UC-04.
2. Specify the two pricing modes and pool configuration; implement readiness/preview and local lifecycle: UC-05 through UC-09.
3. Implement query semantics and option/start-time resolution: UC-10 and UC-11.
4. Implement inventory and reservation invariants, then confirmation/cancellation with transaction/idempotency tests: UC-12 through UC-18.
5. Add remote connection operations, reconciliation, outbound delivery, and optional redemption: UC-19 through UC-22.

Domain behavior should be implemented before connecting the new aggregates to the existing certification controllers. Each phase needs its own review; this document does not authorize pretending that structural types already enforce the listed rules.

## 10. Questions to settle together

| Decision | Alternatives | Proposed discussion starting point |
|---|---|---|
| Pricing details | Both per-option modes are confirmed; exact formula, tiers, FX, and price reconciliation need specification | Define a worked example for each mode before implementing readiness, preview, reserve, and book. |
| Inventory | Dedicated GYG allotment; shared website/GYG inventory | Dedicated allotment matches current isolation; shared inventory needs an authoritative reservation bridge. |
| Pool setup | Existing external pool identity; a small local pool definition | Admins need a named, validated pool to select; UUIDs alone are not an adequate workflow. |
| Source visibility | Require live storefront excursion; independent channel eligibility | Initial gateway supports storefront-dependent visibility only. |
| Editable live configuration | Reject invalidating edits; disable automatically | Prefer explicit disablement rather than a surprising sales shutdown. |
| Booking operations | GYG-only operational records; platform fulfilment integration | Name the operations owner before accepting real customer bookings. |

## 11. Contract references

- [Supplier API overview](https://integrator.getyourguide.com/documentation/overview): option identity across start times, hold requirements, and amendment sequence.
- [Supplier-side endpoints](https://integrator.getyourguide.com/documentation/supplier_endpoints): wire request/response contracts and endpoint-specific errors.
- [GetYourGuide endpoints](https://integrator.getyourguide.com/documentation/gyg_endpoints): outbound availability, redemption, and reactivation operations.

These sources constrain adapters and business behavior. Recheck the exact contract when implementing each protocol operation; the names and IDs in this document describe local use cases, not new external API routes.
