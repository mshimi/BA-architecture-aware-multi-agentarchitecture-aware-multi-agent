# promocode — Application Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 7 files reviewed · docs-only review, no code changed_
_Scope: `promocode/internal/application` (PromoCodeHandler, RedeemPromoCodeHandler, TravelAgencyHandler, PartnerHandler) plus the module-root SPI ports `PromoCodeProvider`, `PromoCodeRedemptions` and `package-info.java`. Cross-checked against the actual consumers: `cart/internal/order/application/ApplyPromoUseCase`, `OrderPaymentListener`, `ReconcilePaidOrderUseCase` and `booking/internal/application/CancelBookingUseCase`._

## What's already good

- The two-port split is exactly right: `PromoCodeProvider` is a pure read returning `Result<Discount, Failure>` (expected business outcomes, not exceptions — mirroring `BookingPricing`), while `PromoCodeRedemptions` is the separate write port called synchronously by cart's on-paid listener, keeping the dependency one-directional with no module cycle.
- Redemption timing is correct: verified that the **only** callers of `record(...)` are `OrderPaymentListener.java:58-59` and `ReconcilePaidOrderUseCase.java:56-57` — both fire strictly after payment. A superseded, expired or never-paid order therefore never holds a redemption; the "abandoned order consumes the code" failure mode does **not** exist here (the risk lives elsewhere — see A1).
- `PromoCodeHandler` layers validation sensibly: format/percentage/window invariants in the domain, cross-aggregate checks (partner active, supplier known) in the handler, DB unique index as the concurrent-writer backstop for code values.
- Commands are nested records per handler, constructor injection, package-private constructors, `@Transactional` on every public method — full convention conformance for the concrete-use-case style.

## Findings

### Logic & correctness

#### A1 [HIGH] Recording a redemption re-checks neither the cap nor active ✅ Fixed 2026-07-26

> **Both halves landed.**
>
> **Promocode side:** `record()` no longer loads-and-increments. It writes the audit row unconditionally — the customer has already paid and the discount was already granted, so refusing here would only lose the record — then calls the atomic `tryRedeem` (domain D1). A redemption landing on a deactivated or fully-redeemed code logs a WARN with code id and order id and leaves `redeemed_count` at its cap, exactly as the finding asks: an ops/marketing signal, not a rejection point.
>
> **Cart side:** `InitiatePaymentUseCase` re-resolves the code as it walks the order's lines, and fails with `ORDER_NOT_READY_FOR_PAYMENT` (422) when it no longer applies to any of them, so an exhausted code is caught *before* money moves rather than after. This required carrying the code string on the order (`orders.promo_code`, migration `V6`) since eligibility is answered per code string, per line. Recorded in `docs/improvements/API-CHANGES-FOR-FRONTEND.md`.
>
> Side benefit: the discount is now recomputed at the same exchange rates as the gross, so the charge no longer mixes an apply-time and an initiate-time FX snapshot — the residual left open by order-shared D5.
>
> Tests: a second order redeeming an exhausted code is audited but cannot push the count past the cap; a redemption on a deactivated code is audited without counting.
- **Where:** `promocode/internal/application/RedeemPromoCodeHandler.java:34-43`; consumer gap evidence: `cart/internal/order/application/ApplyPromoUseCase.java:27` ("Nothing is consumed here — redemption happens only on payment") and cart's own review `cart/docs/order-shared.md:70` (payment initiation does not re-run `excursionDiscount`).
- **Problem:** `record()` loads the code and unconditionally calls `code.redeem()`. Between apply (checkout) and payment (webhook, possibly hours later, or a startup reconcile days later) the code may have been deactivated by an admin or fully redeemed by other orders — the discount is still honored and `redeemedCount` is still bumped, sailing past `maxRedemptions` without any signal. Since eligibility (`checkEligibility`, including `FULLY_REDEEMED`) is evaluated *only* at apply time, `maxRedemptions` is in practice a soft limit: N orders can all apply the last remaining slot of a code and all N later pay. A single-use code handed to one client can be spent several times.
- **Fix:** Two coordinated parts. Promocode-side: make the increment conditional/atomic (domain D1, infrastructure I1) and log a WARN with codeId/orderId when a redemption lands over-cap or on a deactivated code — do still record the audit row, because the customer has already paid and the discount was already granted; this is an ops/marketing signal, not a rejection point. Cart-side (root-summary note, already tracked in cart's docs): re-run the discount resolution in the payment-initiation gate so an exhausted code is caught before money moves.
- **Effort:** M

#### A2 [MED] No release operation — a documented consumer needs one, and cancelled orders skew attribution forever
- **Where:** `promocode/PromoCodeRedemptions.java:14-18` (port has only `record`); consumer promise at `booking/internal/application/CancelBookingUseCase.java:32-33` ("promocode — reverse the redemption attribution recorded on payment … via the `PromoCodeRedemptions` port"); no `unredeem` on `promocode/internal/domain/PromoCode.java`.
- **Problem:** The booking module's cancel use case (currently scaffolding) explicitly documents reversing the redemption on cancellation — but the port exposes no such operation, `PromoCode` has no decrement, and `PromoCodeRedemption` has no released marker. Until that exists: a cancelled-and-refunded order permanently counts toward the code's `redeemedCount` (a single-use code stays `FULLY_REDEEMED` even though the sale evaporated) and permanently inflates the worker/promoter attribution stats the module exists to provide.
- **Fix:** Add `void release(UUID orderId)` to `PromoCodeRedemptions` — idempotent by order id, deleting (or marking) the redemption row and decrementing `redeemedCount` with a floor of 0, in one transaction, mirroring `record`. Coordinate the contract with the fulfilment module before it implements promo-aware cancel.
- **Effort:** L (cross-module API)

#### A3 [MED] The idempotency guard is check-then-act; the loser's rollback takes the payment-marking with it
- **Where:** `promocode/internal/application/RedeemPromoCodeHandler.java:35-37` (`existsByOrderId` probe) vs. the unique backstop `ux_promo_redemptions_order` (`promocode/internal/domain/PromoCodeRedemption.java:22`); racing callers `cart/internal/order/application/OrderPaymentListener.java:55-60` and `ReconcilePaidOrderUseCase.java:53-58`.
- **Problem:** Two concurrent `record()` calls for one order (Stripe webhook delivery racing the startup reconciliation runner, or a redelivered event) can both pass the `existsByOrderId` probe; the second insert then violates the unique index at flush. Because both callers invoke `record()` inside the same transaction that just called `order.markPaid(...)`/`reconcilePaid(...)`, the constraint violation rolls back the *caller's* PAID-marking too. The system self-heals (the winner committed; the loser's event is retried by the modulith registry and then no-ops), but a payment-path transaction failing on a duplicate that the port explicitly promises to swallow ("a replayed order is a no-op") is contract drift plus avoidable error noise.
- **Fix:** Catch `DataIntegrityViolationException` around `redemptions.save(...)` and return (treating the unique-index hit as "already recorded"), or use an `insert … on conflict (order_id) do nothing` query in the adapter. Keep the cheap `existsByOrderId` fast path.
- **Effort:** S

#### A4 [MED] Supplier reference check accepts deactivated suppliers, and reads like a bug even if intended
- **Where:** `promocode/internal/application/PromoCodeHandler.java:112-114`; tri-state contract at `supplier/SupplierQueries.java:18-23`.
- **Problem:** `suppliers.isActiveSupplier(supplierId) == null` only rejects *unknown* ids — a supplier that exists but is deactivated returns `Boolean.FALSE`, which passes, so an admin can restrict a new code to a deactivated supplier and it will simply never match any booking (dead on arrival, no warning). The handler Javadoc says "must be known … a cold-path typo guard", so existence-only may be intentional — but then it contradicts the partner check four lines above (which *does* require active), and calling a method named `isActiveSupplier` for an existence probe is a trap for the next maintainer.
- **Fix:** Capture the tri-state: `null` → `SupplierNotFound`, `FALSE` → either a new `SupplierDeactivated` (consistent with `PartnerDeactivated`) or an explicit `// FALSE (inactive) accepted deliberately: codes may be minted ahead of reactivation` comment. Pick one and make the code say it.
- **Effort:** S

### Organization

#### A5 [MED] "Already deactivated" maps to different statuses per resource
- **Where:** `promocode/internal/application/TravelAgencyHandler.java:42-48` and `PartnerHandler.java:47-53` (repeat deactivation throws `AgencyDeactivated`/`PartnerDeactivated` → 422) vs. `PromoCodeHandler.java:93-101` (throws `AlreadyDeactivated` → 409); mapping at `promocode/internal/web/PromoCodeErrors.java:42-53`.
- **Problem:** The same admin action — deactivating something already inactive — returns 409 `ALREADY_DEACTIVATED` for a code but 422 `AGENCY_DEACTIVATED`/`PARTNER_DEACTIVATED` for an agency or partner. The 422 codes are documented as "a write targeted a deactivated target" (e.g. adding a worker), so reusing them for the repeat-deactivate case both breaks status consistency and overloads their meaning; an admin UI can't distinguish "you already did this" from "this target is frozen".
- **Fix:** Throw dedicated already-inactive errors for agency/partner (mapped to 409 like the code's), or a shared generic `AlreadyDeactivated(kind, id)`. The web tests (`TravelAgencyAdminControllerTest.java:106-108,147-149`) currently pin the 422 behavior and would be updated with intent.
- **Effort:** S

### Readability

#### A6 [LOW] `Request.bookingDate` has no timezone contract
- **Where:** `promocode/PromoCodeProvider.java:34-36`; caller `cart/internal/order/application/ApplyPromoUseCase.java:51` (`LocalDate.now()` — server default zone).
- **Problem:** Booking windows are compared against a caller-supplied `LocalDate` whose zone is unspecified. The cart passes server-local "today"; for a business selling Egypt excursions from a UTC-hosted box, a code's `bookingTill` boundary flips at midnight UTC, not local midnight — an off-by-one-day window on both edges. Date-granular rules make this a marketing nuisance rather than a money bug, but the port should say whose "today" it means.
- **Fix:** Document the expected zone on `Request` (e.g. "business-local date, Africa/Cairo") — or accept an `Instant` and resolve the date inside the module against a configured business zone.
- **Effort:** S

#### A7 [LOW] Fully-qualified `ServiceType` in the command records
- **Where:** `promocode/internal/application/PromoCodeHandler.java:129,135`.
- **Problem:** `CreateCode` and `GenerateBatch` spell `com.example.demo.supplier.ServiceType` inline although the class already imports from that package (`SupplierQueries`) and the entity/port both import `ServiceType` normally — needless visual noise in the two most-read signatures of the handler.
- **Fix:** Add the import, use the simple name.
- **Effort:** S

### Performance

#### A8 [LOW] Batch generation probes uniqueness once per code and never against its own batch
- **Where:** `promocode/internal/application/PromoCodeHandler.java:83-89` (loop) and `:118-126` (`freshGeneratedCode` probes `existsByCode` per candidate; `saveAll` flushes only at commit).
- **Problem:** A 500-code batch issues ~500 `existsByCode` selects inside one transaction (fine for an admin cold path, but easy to halve), and the probe checks the DB only — codes generated earlier in the *same* batch are not yet persisted, so an intra-batch collision would surface as a unique-index violation aborting the whole batch. At 500 draws from 32^8 the probability is ~1e-7, so this is a robustness nit, not a live bug.
- **Fix:** Track a local `Set<String>` of values generated in the current batch and check it alongside the DB probe; optionally generate all candidates first and do one `existsByCode`-style bulk check.
- **Effort:** S

## Minor items (uncurated)

- `PromoCodeHandler.MAX_BATCH` (=500) is duplicated as the literal `@Max(500)` in `GenerateBatchRequest` (`promocode/internal/web/PromoCodeAdminController.java:114`) — two sources for one business bound.
- `RedeemPromoCodeHandler.record` throws `CodeNotFound` for an unknown `promoCodeId` — correct fail-loud choice for a data-integrity impossibility, but worth a Javadoc line since the caller is an async listener whose retry will never succeed (poison message → dead-letter via the event registry's incomplete-publication log).
- `TravelAgencyHandler.update` correctly refuses updates to a deactivated agency (`AgencyDeactivated`), which is exactly the meaning that exception was built for — A5 is only about the *repeat-deactivate* reuse.
