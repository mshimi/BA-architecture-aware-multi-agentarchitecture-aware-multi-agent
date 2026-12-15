# Option operating rules

Admin controls in **Options & pricing** now configure attendance and ticket categories. Each command uses the product version and an idempotency key. Changes go through `GygProduct` and its owned `GygOption`; unchanged settings do not increment the revision. Existing product snapshots persist these sections, so no database migration is needed.

| Control | Use case | Source of values |
| --- | --- | --- |
| Configure attendance | `ConfigureOptionAttendanceUseCase` | Existing mapped pickup areas/rules or current catalog meeting-point address. The backend validates the source still offers them. |
| Use catalog ticket categories | `ConfigureOptionTicketingUseCase` | Catalog admission ages, child excursion/transfer price bands, participant limits and costing basis. Only ambiguous GYG category names need admin selection. |
| Cancellation policy (information only) | No admin setup required here | Managed on the GYG side. Minimum booking lead hours remain in GYG module configuration. |

The controllers expose GET `.../options/{optionId}/rules` and POST suffixes `/attendance`, `/ticketing`. All routes are under the existing environment/product admin path. No source modules import GYG. The neutral catalog pricing-profile read response now supplies minimum age and child admission facts, adapted through GYG-owned HTTP DTOs.

## Validation and scope

- Only unlinked draft options can change these rules. Other configuration sections, supplier identities and sibling options are preserved.
- Attendance cannot replace or silently regroup pickup areas. Different pickup windows do not prevent grouping.
- Individual categories are distinct with non-overlapping ages, valid source fare mapping and consistent quantity limits. Participant bounds come from catalog; a null maximum remains unlimited rather than an invented 100-person limit. Group ticketing permits one group ticket per booking.
- Source-derived selling prices and ticket units must agree on individual versus group costing. Managed prices must match the ticket categories in both editing directions.
- Children retain dated catalog cost calculations by actual age. Channel category/seat-consumption translation in the live Supplier API remains a later integration step.
- Cancellation policy text is not required or sent through the Supplier Integration API. The page identifies it as managed in the GYG Supplier Portal, not as missing configuration. The legacy `/booking-terms` endpoint and saved snapshot fields remain for compatibility only; reference/text are optional internal notes and do not depend on module lead-time settings. No existing data is deleted.
- These flags represent saved draft configuration, not live sales readiness. Listener reconciliation, category enforcement in live bookings, lead-time enforcement and remote GYG synchronization remain part of booking integration. The admin price calculator remains a cost preview and does not establish ticket eligibility.

Verification covers domain constraints, source minimum-age rejection, aggregate persistence/reload, idempotent replay, no-op revisions, stale edits, sibling isolation and frontend/browser controls.

Reference: https://integrator.getyourguide.com/documentation/supplier_endpoints — cancellation requests identify the booking; they do not exchange cancellation-policy text.

## Catalog ticket mapping

The GYG-owned source gateway receives child policy bands (EXCURSION, TRANSFER or BOTH), minimum and maximum participants, and admission facts through the neutral catalog HTTP read contract. Neither module imports the other's implementation.

The rules GET includes a `catalogTickets` proposal and source fingerprint. The editor defaults to this proposal; ages, source fares and participant limits are read-only. Saving submits `fromCatalog: true` and `catalogFingerprint` through the existing versioned, idempotent command. The backend checks the current source again and rejects altered limits, mixed-cost categories or stale source facts. The saved policy records `fromCatalog`, with missing flags on older snapshots read as false. No data migration or automatic alteration of existing options is needed.

Adult pricing begins after the catalog's oldest child band, subject to admission restrictions; it is not hardcoded to 18. Uncovered child ages use the catalog's full-cost fallback. Adjacent child bands merge only when both excursion and applicable transfer percentages match. Meeting-point options do not use transfer cost percentages. A single resulting child band maps to CHILD; multiple bands require explicit distinct INFANT / CHILD / YOUTH mappings. More than three child cost bands block automatic mapping and require a separate channel-pricing decision. No expensive band is silently replaced with a cheaper price. Group options inherit participant bounds and use one group ticket.

This is a saved catalog-derived snapshot. Automatic source-change reconciliation remains deferred to the planned listener integration. Live GYG category price publication is not implemented by this editor; the dated source cost and selling-price calculation remains separate.
