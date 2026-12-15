# Dated option price preview

Delivered 2026-09-09. This implements the pricing slice of UC-06 through PreviewOptionPriceUseCase. The broader readiness/availability PreviewOptionUseCase remains a contract.

## Admin story

As an admin, I open **Preview dated price** on a saved option, choose a local departure date and starting time, and enter a sample party. I can inspect the excursion NET, transfer NET, complete NET, priced lines and selling total before proceeding with further configuration.

The option needs a saved schedule and pricing policy. Adults are a count; each child is entered once with age 0–17. Samples contain 1–100 people. For managed pricing, I explicitly choose ticket quantities: individual quantities must sum to the sample party size; GROUP accepts one whole group booking. Category ages and ticket limits are not validated by this price-only illustration.

When I change the date, time or party, the previous successful result disappears. Errors retain inputs for correction/retry. A changed owner version requires reopening the preview. Requests time out after 30 seconds. Upstream operational exceptions remain errors; they never become zero prices or sold-out results.

## Calculation rules

- Read the saved owner snapshot; never save, lock, increment versions, reserve inventory, activate sales or publish remotely.
- Restrict-source policies filter the selected starting times and inclusive date windows. The catalog then resolves the actual dated occurrence. Inheritance does not imply every day runs.
- Reuse catalog BookingQuoteUseCase through the neutral public ChannelNetPricePreview interface. It allows unpublished excursions for trusted admin preview, while retaining departure, party/admission, release, stop-sale, supply capacity and price-rule checks.
- The preview uses NET before catalog offers and storefront markup. There is no implicit FX. Source pricing must match source currency; independently managed prices can have their own currency, displayed separately from NET.
- Single pickup uses its current catalog cost. Grouped pickup uses the option's saved effective unit for every member area, even if one member originally cost less. All saved areas must still be covered in the saved currency.
- The catalog transfer children policy applies to the effective group unit. For example, EUR 70 per adult with a 50% child band yields EUR 175 transfer NET for two adults and one child. Recalculate from the policy, never infer a ratio from an old rounded or zero amount.
- Shared source pricing combines excursion and transfer per unit, applies the selected markup/commission and rounding once to that unit, multiplies by quantity, and sums the rounded lines.
- Private source pricing preserves one whole-party bracket plus the party transfer total. It does not invent per-person allocations. Multiple independent groups in one sample are not supported yet.
- Managed pricing sums the authored category/group prices only. Transfer and source costs remain visible for comparison but are not added to the managed selling total.
- Return the source IANA zone and dated UTC offset. Ambiguous/nonexistent local times at clock changes are rejected. Departures must be future occurrences.
- Show a notice for on-request source excursions. A calculated price does not establish GYG instant-booking eligibility.

## API and DDD boundaries

POST /api/admin/getyourguide/environments/{environment}/products/{productId}/options/{optionId}/pricing/preview

This POST is a read-only calculation with a structured party. It requires authenticated ADMIN and normal CSRF protection, and returns Cache-Control: no-store. It needs no Idempotency-Key because it writes nothing.

Example source request:

    {"expectedVersion":2,"date":"2026-09-16","time":"08:00","adults":2,"childAges":[5],"quantities":[]}

For managed pricing, quantities contains entries such as category ADULT/count 2 and CHILD/count 1. No price values or pickup overrides come from this request; both are resolved from the saved option policy.

Response includes owner version, option revision, departure/zone, quotation time, exact decimal strings, source schedule/price-rule references, selling lines, total and limitations. Invalid sample/unsupported departure/unavailable rate is a 400 with a reason; missing product/option is 404; stale version is 409. Source exceptions propagate as operational errors, not pricing results.

GYG imports only catalog public contracts through CatalogOptionNetQuoteGateway. Catalog has no GYG imports. PreviewPriceCalculation is annotation-free domain arithmetic. The handler coordinates detached reads and the source port; no new aggregate, child repository or database migration is introduced.

## Validation performed

55 backend tests passed: 13 new calculation/adapter/handler/controller checks plus existing PostgreSQL creation/repository, pricing and module dependency checks. TypeScript, GYG ESLint and 13 existing frontend tests passed.

Live localhost browser checks:

| Scenario | Observed result |
|---|---|
| Missing schedule/pricing | Preview button disabled with prerequisite help |
| Horse riding, child age 5 | Source rejects below its minimum age of 8 |
| Horse riding, two adults + child age 10, 16 September, 06:30 and 16:30 | NET EUR 72.80; 20% markup gives EUR 87.36; correct Africa/Cairo +03:00 |
| Changed starting time | Old result hidden until recalculation |
| Private boat Wednesday | No scheduled departure; explicit reason |
| Private boat Thursday | Departure exists, but source has no configured price; explicit reason |
| Two group tickets | Blocked; this preview accepts one group booking |
| Dolphin highest-price pickup group, two adults + child age 5 | Saved EUR 7 pickup unit yields EUR 21 transfer; excursion NET 57.50; 20% commission gives EUR 98.13 |
| Same Dolphin option, managed Adult 70 / Child 35 | Selling total EUR 175, no transfer added again |
| Managed quantities do not match sample party | Calculation blocked |

Successful whole-private-party arithmetic is covered by automated tests; the live private-boat fixture has no rate, so a successful live group quote was not claimed.

Test preparation changed only existing SANDBOX E2E drafts: TEST 05 private-boat schedule now inherits source (owner version 8); TEST 04 highest-price Dolphin option now inherits source and has managed Adult EUR 70 / Child EUR 35 (owner version 3). Other sibling configuration and source catalog records were preserved. Price-preview requests themselves did not change versions.

Evidence screenshots are stored in the workspace output/playwright folder: gyg-dated-group-preview.png and gyg-dated-managed-preview.png.

## Remaining scope

Full ticket-category/age/source-fare mapping and limits, source offer policy, multiple-group allocation, optional FX, GYG inventory/cutoff/readiness, and live Supplier API advertisement/reservation pricing still require their own implementation. Source-change listeners remain deferred. This price preview is not a live offer or a reservation promise.
