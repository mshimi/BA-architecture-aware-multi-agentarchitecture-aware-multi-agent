# Option pricing configuration

Delivered 2026-09-09: local draft pricing policy editor, persistence, and complete-NET percentage arithmetic.

## Admin stories

As an admin, I open **Configure pricing** on a draft option and choose either managed complete selling prices or a policy derived from source costs.

As an admin managing prices, I choose a currency and enter one complete price per participant category, or one GROUP ticket price. The amount already includes pickup. A free category may have a zero price. Saving does not add transfer or another markup to these authored prices.

As an admin using source costs, I choose the percentage calculation explicitly and select rounding. Source currency is also the selling currency in this delivery; automatic FX is deferred. The editor explains both formulas using an illustrative cost of 100:

| Method | Formula | At 20% |
|---|---|---|
| ADD_MARKUP | completeNet × (1 + percentage / 100) | 120 |
| COVER_COMMISSION | completeNet ÷ (1 − percentage / 100) | 125 |

The percentage is separate from storefront markup. The pure domain calculation accepts a complete NET amount in the policy currency; its caller must include the applicable transfer component exactly once. Dated catalog quotation, private group-cost allocation, and booking/availability wiring are still pending. This editor saves the policy; it does not calculate an actual dated customer quote.

As an admin, I can reopen saved values, cancel unsaved changes, and deliberately switch modes. Source lookup failure blocks source-policy saves but does not prevent independent managed pricing.

## Product and option rules

- The owning product and target child must be DRAFT; the child must have no remote link and be UNLINKED.
- The owner remains the persistence/concurrency boundary. One pricing change increments the owner version and child configuration revision once and updates audit. Equal canonical pricing is a no-op.
- Schedule, content, mappings, supplier identity, siblings, remote state, and all other configuration sections are preserved.
- Managed categories must be distinct and purchasable. COLLECTIVE is rejected; GROUP cannot mix with participant categories. When ticketing already exists, managed categories must exactly match it.
- Prices must be nonnegative, in the selected currency, with no fractional amount beyond currency precision. Boundary input and read amounts use decimal strings to preserve monetary precision in JavaScript.
- This initial editor accepts untiered prices only. Existing participant tiers are displayed and protected from accidental replacement by the managed editor.
- Percentage accepts at most four fractional digits. Markup is 0–1000%; commission is 0–less than 100%. Rounding is HALF_UP, CEILING, or DOWN, performed once at currency precision.
- A source policy requires a mapped existing source with matching currency. A saved pickup group must use that currency as well. Catalog group costing is informational; it does not silently force the GYG retail ticket unit.
- Older FromSource snapshots without adjustmentMethod retain their prior ADD_MARKUP meaning. No SQL migration is needed.
- Saving does not enable sales, publish remotely, refresh source snapshots, or react to catalog changes. Source listeners remain deferred.

## Contracts and endpoints

ConfigureOptionPricingUseCase and ConfigureOptionPricingHandler implement the pricing section of UC-04. Full ConfigureOptionUseCase replacement remains unimplemented.

POST /api/admin/getyourguide/environments/{environment}/products/{productId}/options/{optionId}/pricing

Requires authenticated ADMIN, normal CSRF protection, Idempotency-Key, and expectedVersion. Returns the updated ProductView; invalid input returns 400, missing identity 404, and stale versions or conflicting retry keys 409. The shared transactional command journal replays successful identical retries without consulting changed source data or overwriting later edits.

Managed example:

    {"expectedVersion":4,"pricing":{"mode":"MANAGED","currency":"EUR","prices":[{"category":"ADULT","amount":"70.00"},{"category":"CHILD","amount":"35.00"}],"percentage":null,"adjustmentMethod":null,"roundingMode":null}}

Source example:

    {"expectedVersion":4,"pricing":{"mode":"FROM_SOURCE","currency":"EUR","prices":[],"percentage":"20","adjustmentMethod":"COVER_COMMISSION","roundingMode":"CEILING"}}

GET on the same path plus /source returns current costCurrency and groupCosting, admin-only and no-store. Saved product details expose configuration.pricing without recalculating prices.

Catalog supplies neutral PricingProfile through its public ExcursionChannelSourceQueries API. GYG adapts this through OptionPricingSourceGateway. Catalog imports no GYG types; domain objects remain annotation-free.

## Validation

Backend: 54 tests passed across the focused suites, including legacy snapshot compatibility, domain arithmetic/validation, PostgreSQL persistence and read projection, preserved sibling/schedule/identity, no-op version, idempotent replay after later edits/source disappearance, rejected precision/currency/mode mixing/missing method, admin boundaries, and module dependency checks.

Frontend: TypeScript, GYG ESLint, and 13 existing GYG tests. Live localhost browser checks use the existing SANDBOX E2E TEST 05 product: managed ADULT 70 / CHILD 35 / INFANT 0, negative/excess-precision rejection, saved values reopening, unchanged save, explicit source mode, missing-method and 100%-commission rejection, 20% commission with CEILING, saved markup mode, cancelled group changes, and managed GROUP 150.50 on the private boat sibling. Existing two starting times stay intact. These are local draft tests; no remote publication occurs. Final test product version is 7: horse option uses 20% markup/CEILING, private boat has GROUP EUR 150.50, and the Safari sibling remains unconfigured. The two horse starting times remain 06:30 and 16:30. A development-server restart exposed a hanging browser request; pricing requests now have a 30-second timeout so errors retain values and can be retried with the same command key. A subsequent browser save and reopen succeeded; the timeout branch itself was not separately simulated.

## Dated preview follow-up

The subsequent [dated price preview delivery](DATED_PRICE_PREVIEW.md) now composes actual source NET, child transfer discounts and saved grouped pickup units for admin samples. Its scope and verification supersede the dated-preview deferrals above.

## Next work

Ticket ages and participant limits, tiered pricing, multiple-group allocation, optional FX policy, live availability pricing, and sales readiness. These must be completed before using this configuration for live offers or bookings.
