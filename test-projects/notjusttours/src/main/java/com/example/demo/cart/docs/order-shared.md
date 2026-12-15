# booking — Order, Shared Gateways & Queries Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 42 files reviewed · docs-only review, no code changed_
_Scope: the order/checkout side of the split booking↔cart pair. In the current tree the order sub-module and the gateways live in the **cart** module: `cart/internal/order/**` (22 files), `cart/internal/external/**` (9 gateways) + `cart/internal/shared/**` (3), plus the cart-root contract types they publish (`OrderEvent`, `PaidOrder`, `PaidOrders`). On the booking side: module root (`booking/BookingEvent`, `package-info`), `booking/internal/external/CartGateway`, `booking/internal/queries/**` (4), `booking/internal/logging/DomainFlowLogger`. The scope brief's paths (`booking/internal/order`, `booking/internal/shared`) predate the module split; file counts match one-to-one. `cart/internal/cart/**` and `booking/internal/**` are other reviewers' scope and were only consulted as evidence._

All paths below are relative to `src/main/java/com/example/demo/`.

## Order (checkout & payment)

### What's already good
- The shared-row order model is genuinely clever and well defended: `Order` holds its lines through the read-only `OrderItem` interface so it can never mutate cart state, and the `@ManyToMany` join-table choice is explicitly justified by the supersede history (`cart/internal/order/domain/Order.java:123-136`) — a subtle invariant documented where it matters.
- The webhook-vs-reconcile double-fulfilment race is anticipated and actually covered: `@Version` exists specifically for it (`Order.java:47-54`), `reconcilePaid` is idempotent (`Order.java:243-245`), `OrderPaymentListener` swallows duplicate deliveries (`OrderPaymentListener.java:44-46`), and the frontend gets a dedicated `/status` polling endpoint for the webhook-vs-redirect gap (`cart/internal/order/web/OrderStorefrontController.java:153-160`).
- Ownership scoping is consistent on **every** storefront order endpoint — all reads/mutations go through `findByIdAndOwner`/`findByReferenceAndOwner` and `customerId(actor)` rejects non-customers (`OrderStorefrontController.java:85,96,157,164,174,180-185`). No per-order ownership hole was found in this scope.
- Money math is pushed into pure, tested domain records (`PaymentSettlement`, `PromoDiscount`, with `PaymentSettlementTest`/`PromoDiscountTest`), and the typed `OrderException` hierarchy is exhaustively switched into precise status codes (`OrderStorefrontController.java:191-223`).

### Findings

#### Logic & correctness

#### A1 [HIGH] Superseding an order never cancels its live Stripe session ✅ Fixed 2026-07-26

> **What landed:** the cancellation happens inline in `CheckoutCartUseCase`, immediately before `order.supersede(...)`, using the same guard as the two existing sites (`AWAITING_PAYMENT` + non-null `paymentIntentRef` → `payments.cancelSession(...)`). Inline rather than a listener on `OrderEvent.Superseded`, because it must be atomic with the supersede — an after-commit listener leaves exactly the window the finding describes. The Javadoc's "cancelling its payment session is the payment listener's job" is corrected to say what the code now does and why.
>
> Paired with payment F1: the residual in-flight case (customer already submitting payment as the supersede commits) can no longer vanish — it surfaces as `PaymentEvent.Unreconciled` and an admin notification.
>
> Tests (`CheckoutFlowIntegrationTest`, with the `PaymentGateway` port mocked so the call is observable): superseding an `AWAITING_PAYMENT` order cancels its session and leaves it `SUPERSEDED`; superseding an order that never reached payment touches the gateway not at all.
- **Where:** `cart/internal/order/application/CheckoutCartUseCase.java:93-98` (claim at line 34); `cart/internal/order/domain/Order.java:269-273`
- **Problem:** The checkout Javadoc says "cancelling its payment session is the payment listener's job", but no listener consumes `OrderEvent.Superseded` (only `cart/internal/logging/DomainFlowLogger.java:41-42` logs it) and `supersede()` doesn't touch the session. An `AWAITING_PAYMENT` order that gets displaced keeps an open Stripe session until `payUntil`; the old tab can still pay it. The webhook then lands on a SUPERSEDED order and is refused as "late payment — ops refund" (`OrderPaymentListener.java:47-52`): the customer is charged, gets nothing, and may pay the *new* order for the same items a second time.
- **Fix:** Cancel the displaced order's session where expiry already does it — either inline in `CheckoutCartUseCase` before `order.supersede(...)`, or a `@EventListener` on `OrderEvent.Superseded` mirroring `OrderCartRemovalListener`. Correct the Javadoc.
- **Effort:** S

#### A2 [HIGH] Concurrent checkout double-submit defeats the single-holder rule ✅ Fixed 2026-07-26

> **What landed:** checkout serializes itself per owner. `CheckoutCartUseCase.execute` now opens with `findAllActiveByOwnerForUpdate` — the same native cart-items query with `FOR UPDATE OF c` — so the second concurrent submit blocks on the row lock until the first commits, then re-reads at the new row version and takes the ordinary supersede path. Concurrent tabs now genuinely behave like sequential ones, which is what the Javadoc always claimed (it is corrected to explain the mechanism).
>
> Chosen over the `@Version`-on-`CartItem` alternative because the lock makes the loser *wait and succeed* rather than fail with an optimistic-locking error the customer would see as a 409 on a legitimate action. `@Version` on the cart aggregate is still worth having for the lost-update problem in `cart.md` A1 (Phase 4) — the two are complementary, not alternatives.
>
> Only checkout takes the lock; every read-only cart path still uses the unlocked query. Test: the two queries return the same rows (they are separate copies of one SQL statement, so drift between them would silently change what checkout operates on) — the serialization itself is Postgres's, not something a non-flaky test can assert.
>
> **Deliberately not done here — idempotency keys on `/checkout` and `/{id}/payment`.** The execution plan pairs them with this finding, but they solve a different problem (a *retried* request, e.g. the customer double-clicking through a flaky connection) and only work if the client sends the key, so they need a frontend contract change plus the platform-wide convention the root README lists for all money-moving POSTs. The double-submit race this finding describes is closed by the lock alone. Note `/{id}/payment` is already guarded server-side: `freezeForPayment` rejects a non-`CHECKOUT` order.
- **Where:** `cart/internal/order/application/CheckoutCartUseCase.java:62-103`; `cart/internal/order/domain/Order.java:127-131`; `cart/internal/cart/domain/CartItem.java:35` (no `@Version`)
- **Problem:** Two simultaneous `POST /api/orders/checkout` requests both run `findActiveHoldingAnyOf` before either commits, see no holder, and each creates an ACTIVE order over the same cart-item rows. Nothing stops this at the DB level: the `order_items` join table deliberately has no unique constraint (needed for supersede history) and `CartItem` has no `@Version`, so the concurrent `saveAll` doesn't conflict either. Both orders can be frozen and paid → double charge and double fulfilment for the same items. The Javadoc's "concurrent tabs converge because supersede is idempotent" (lines 39-40) only holds for *sequential* submits.
- **Fix:** Serialize checkout per owner: a Postgres transaction-scoped advisory lock on `ownerId` at the top of `execute`, or add `@Version` to `CartItem` so the re-hold write (`renewHold`) makes the loser roll back. Add a concurrency test.
- **Effort:** M

#### A3 [HIGH] Late-webhook policy and startup reconciliation contradict each other (refund + auto-fulfil) ✅ Fixed 2026-07-26

> **The policy, now enforced in both paths: a payment that lands after the window is refused once, permanently, and visibly.** Implemented as the finding's second option — a persisted marker the reconciliation excludes:
>
> - `Order.refuseLatePayment()` stamps `late_payment_refused_at` (migration `V4`) and raises `OrderEvent.LatePaymentRefused(orderId, paymentSessionRef)`. Idempotent, so a redelivery re-alerts nobody.
> - `OrderPaymentListener` calls it on the late branch instead of only logging, so the "needs ops refund review" instruction is finally safe to act on.
> - `findStranded()` excludes stamped orders, so reconciliation can no longer resurrect one after ops refunded it.
> - `notification` raises it as a `PAYMENT_MISMATCH` admin notification via `OrderAdminListener` — same triage job as payment F1's unreconciled charge, so it reuses that kind.
>
> **Also corrected while here:** lateness was judged with `Instant.now()`, i.e. by *when the listener ran*. Delivery is asynchronous and retried, so an on-time payment could be refused for being reported late. It now compares `event.occurredAt()` — when the payment actually succeeded — against `payUntil`.
>
> **Residual case, deliberately left as-is:** if the app is down when a *late* payment's webhook arrives, the listener never runs, nothing gets stamped, and reconciliation will honour the order on restart. Closing that needs the paid-at timestamp carried back through `PaymentGateway.Paid` so reconcile can apply the same window test — worth doing with payment F4 (refund/dispute webhooks), which that path also needs. It is no longer a *contradiction* between two policies, just a gap in one of them.
- **Where:** `cart/internal/order/application/OrderPaymentListener.java:47-52` vs `cart/internal/order/application/ReconcilePaidOrderUseCase.java:44-62` and `cart/internal/order/infrastructure/OrderJpaRepository.java:47-55`
- **Problem:** A payment success arriving after the window (order EXPIRED or past `payUntil`) is refused by the listener and logged "needs ops refund review". But `findStranded()` includes EXPIRED/PAYMENT_FAILED orders with a session ref forever, and `reconcilePaid` deliberately honours them (`Order.java:242-254`). So: ops refunds the customer as instructed → next app restart, reconciliation finds the session still `paid` at Stripe (a refund does not un-complete a checkout session; `payment/internal/StripePaymentGateway.java:142,165` still yields `Paid` off the SUCCEEDED record) → the order is marked PAID and bookings are minted. Customer ends up with both the refund and the bookings.
- **Fix:** One policy. Either the listener also honours genuinely-paid late orders (making the ops-refund note obsolete), or refused-late orders get a persisted marker (e.g. `PAYMENT_REFUSED_LATE`) that `findStranded()`/`reconcile` excludes, and refunds are recorded so reconcile can skip refunded sessions.
- **Effort:** M

#### A4 [HIGH] Charge-path currency conversion silently falls back to "unconverted" when a rate is missing ✅ Fixed 2026-07-26

> **What landed:** the currency SPI gained `convertStrict` (see currency `queries-web.md` Q1), and all three money-moving cart call sites use it — `InitiatePaymentUseCase` (the charged amount), `ApplyPromoUseCase` (the frozen discount subtracted from it) and `PaidOrdersAdapter` (the per-line grosses that become booking sales/netSales and finance postings). `CurrencyGateway.convertStrict` translates `CurrencyException.ExchangeRateRequired` into `OrderException.NotReadyForPayment` at the module boundary, so a missing rate now fails the payment attempt with the existing typed failure instead of charging a number in the wrong unit. `CurrencyGateway.convert` remains for display and says so.
- **Where:** `cart/internal/order/application/InitiatePaymentUseCase.java:89-97`; `cart/internal/external/CurrencyGateway.java:22-25`; root cause `currency/internal/queries/ExchangeRateConverter.java:34`
- **Problem:** The amount actually charged is computed with `CurrencyGateway.convert`, whose contract is "best-effort — unconverted if no rate": a missing rate returns the raw number in the *wrong* currency unit-for-unit (an EGP 5000 line under a USD cookie becomes a 5000 USD charge; the reverse is a massive undercharge). The same converter feeds `ApplyPromoUseCase.java:71-72` and `PaidOrdersAdapter.java:57-60`. The currency module tries to guarantee active currencies have rates (`currency/CurrencyException.java:17`), which lowers likelihood — but the charge path has zero defense if that invariant ever slips (deactivated currency still frozen on old cart items, base-currency change).
- **Fix:** Add a strict `convertOrThrow` (empty-rate → typed failure → 422/`NotReadyForPayment`) and use it on all money-moving paths; keep best-effort for display only.
- **Effort:** S

#### D5 [HIGH] Paid-order settlement is recomputed from live FX at fulfilment time, not frozen at payment ✅ Fixed 2026-07-26

> **What landed:** `freezeForPayment` now also freezes the per-line gross that produced the charge, in a new `orders.frozen_line_gross` JSON column (migration `V5`, `FrozenLineGross` value type). `PaidOrdersAdapter` settles from that snapshot instead of re-converting each line at fulfilment-time rates.
>
> **Keyed by item id, not list position** — `order.items()` is a `@ManyToMany` with no ordering guarantee, so a positional array could pair a line's money with a different line. `FrozenLineGross` is a plain record, deliberately not `@Embeddable`, since Hibernate's structured-JSON path bypasses the Jackson format mapper.
>
> **All-or-nothing, with a logged fallback.** The snapshot is used only when it covers every item; otherwise the adapter converts as before and logs a WARN naming the order. That path exists for orders already `AWAITING_PAYMENT` when this shipped — failing them instead would strand real in-flight payments — and drains within a pay window, since nothing new can be frozen without the snapshot. Mixing frozen and freshly-converted lines is refused because the discount and fee would then be apportioned across two different rate snapshots.
>
> Test: an order whose frozen gross (100.00) deliberately differs from what re-converting its own breakdown would give (120.00) settles to `sales` 100.00 / `netSales` 96.50 — i.e. the frozen figure wins.
>
> **Still open (the finding's last sentence):** the promo `discountTotal` is still converted at *apply* time while the gross is converted at *initiate* time, so the frozen charge can still mix two rate snapshots. Narrower than the original bug — both are now inside the checkout window rather than hours apart — but it is the same class of problem, and it belongs with promocode A1 (re-validate the promo at payment), which has to recompute the discount there anyway.
- **Where:** `cart/internal/order/application/PaidOrdersAdapter.java:57-61`; `cart/internal/order/application/InitiatePaymentUseCase.java:104-117`
- **Problem:** `freezeForPayment` freezes only the scalar `chargeTotal`; the per-line grosses-in-payment-currency are discarded. When the fulfilment module later pulls the `PaidOrder` snapshot, `PaidOrdersAdapter.freeze` re-converts each line with *current* rates and apportions the frozen discount and fee over that. Fulfilment normally follows within seconds, but the event-retry and startup-reconcile paths run hours or days later — if rates moved, per-line `sales`/`netSales` no longer sum to what the customer actually paid, and finance ledgers the wrong figures. Related: the promo `discountTotal` is converted at apply time (`ApplyPromoUseCase.java:71-72`) while gross is converted at initiate time, so even the frozen charge mixes two rate snapshots.
- **Fix:** Persist the per-line gross in payment currency on the order at `freezeForPayment` (small JSON column, or on `markPaid`), and have `PaidOrdersAdapter` settle from that instead of re-converting.
- **Effort:** M

#### D6 [MED] Per-line rounding drift in `PaymentSettlement.apportion` contradicts its "sums back" contract ✅ Fixed 2026-07-26

> **What landed:** largest-remainder apportionment. The totals (`grossTotal − discount`, then `− fee`) are computed once in the currency's scale; the first n−1 lines round as before and the last line takes the exact remainder, so the per-line `sales`/`netSales` sum to the charge total to the cent. The floor-at-zero rule still wins where the two conflict, and both running totals are accumulated from the *clamped* values so a pathological input can't produce a negative line. Test added for the drift case the finding names (three equal lines, 10.00 discount: 6.67 / 6.67 / 6.66 summing to 20.00, previously 3 × 6.67 = 20.01).
- **Where:** `cart/internal/order/domain/PaymentSettlement.java:38-44` (claim at lines 12-14); `shared/domain/money/Money.java:35`
- **Problem:** Each line's `sales`/`netSales` is independently rounded HALF_UP to the currency's fraction digits by `Money.of`, so the lines can drift a cent or two from `grossTotal − discount` and from `charge − fee` — yet the Javadoc promises "the per-line sales sum back to the order's charge total". Any downstream sum-vs-chargeTotal consistency check will intermittently fail.
- **Fix:** Largest-remainder apportionment: compute n−1 lines as today and assign the last line the exact remainder (flooring at zero unchanged). Update `PaymentSettlementTest` with a drift case (e.g. 3 equal lines, 10.00 discount).
- **Effort:** S

#### D7 [MED] Order lifecycle mutators enforce no source state — all invariants live in callers
- **Where:** `cart/internal/order/domain/Order.java:228-233` (`markPaid`), `264-266` (`markPaymentFailed`), `269-273` (`supersede`), `276-279` (`expire`)
- **Problem:** `markPaid` Javadoc says "AWAITING_PAYMENT (within window) → PAID" but the method transitions from *any* status; `expire` would happily stamp a PAID order EXPIRED. Today every caller filters first (`OrderPaymentListener.java:44-52`, `findExpired`'s status predicate), but one future caller that forgets a guard silently corrupts a paid order. `reconcilePaid` (242-254) shows the intended pattern — guards in the aggregate.
- **Fix:** Add source-state guards to `markPaid`/`markPaymentFailed`/`supersede`/`expire` (throw `IllegalStateException` like `reconcilePaid`), keeping the callers' checks as the user-facing branch.
- **Effort:** S

#### A8 [MED] Transfer lines are never re-validated at checkout or payment
- **Where:** `cart/internal/order/application/CheckoutCartUseCase.java:121-127`; `cart/internal/order/application/InitiatePaymentUseCase.java:93-98`
- **Problem:** `notBookable` returns `false` for anything that isn't an `ExcursionCartItem`, and the payment gate builds transfer lines with no liveness/staleness check at all — a delisted trip or one whose release window (`releaseHours`) has passed can still be paid. The class Javadoc claims "every item is still bookable (the hard stale-item guard)" (lines 28-29), which is only true for excursions.
- **Fix:** Add a transfer check per line at both gates — a lightweight `TransferGateway` liveness lookup or a re-quote of `tripId` at the frozen pickup time, adding stale ids to the same `ItemsNotBookable` list.
- **Effort:** M

#### A9 [MED] Promo is not re-validated at payment; redemption is only recorded after payment ✅ Fixed 2026-07-26 (re-validation half)

> **What landed:** `InitiatePaymentUseCase` re-resolves the promo as it walks the lines and fails with `ORDER_NOT_READY_FOR_PAYMENT` (422) when the code no longer applies to any of them — an admin deactivated it, or other orders took its last slot since checkout. The code string is now kept on the order (`orders.promo_code`, migration `V6`) because eligibility is answered per code string, per line. Frontend impact recorded in `docs/improvements/API-CHANGES-FOR-FRONTEND.md`. Paired with promocode D1/A1, which makes the redemption count itself atomic and capped.
>
> Also closes the FX residual from D5: the discount is recomputed here at the same rates as the gross, so the frozen charge no longer mixes an apply-time and an initiate-time snapshot.
>
> **The second half stands:** redemption is still recorded only *after* payment, so between initiation and the webhook a slot is reserved by nobody. Narrower than before (the cap now holds at redemption), but a true reservation would need a hold-and-release protocol — see A2 in the promocode review, which wants a release operation for cancelled orders anyway.
- **Where:** `cart/internal/order/application/InitiatePaymentUseCase.java:104-106`; `cart/internal/order/application/OrderPaymentListener.java:58-60`
- **Problem:** The discount frozen at apply time is applied to the charge without re-checking the code: between apply and pay (up to 30 min checkout + 30 min pay window) the code can be deactivated or reach `FULLY_REDEEMED` via other orders — nothing reserves the redemption until the webhook records it post-payment. Concurrent checkouts can therefore over-redeem a capped code, each legitimately paying a discounted total.
- **Fix:** Re-run `PromocodeGateway.excursionDiscount` in the `InitiatePaymentUseCase` gates (drop or reject on failure), and consider reserving the redemption at freeze with release on expiry/supersede.
- **Effort:** M

#### W10 [MED] ~~GET order endpoints mutate the order and can silently destroy an applied promo~~ ✅ fixed 2026-08-10
- **Was:** `GET /api/orders/{id}` and `/by-reference/{reference}` called `syncCurrency`, which wrote —
  changed `paymentCurrency` and, via `Order.changeCurrency`, cleared any applied promo. A prefetcher, a
  second tab, or a probe could re-price the order and delete the customer's promo without user action.
- **Fixed as proposed:** both GETs are `@Transactional(readOnly = true)` and take no currency at all;
  the sync is the explicit `PATCH /{id}/currency` (currency still from the cookie, never a body field),
  called by `CheckoutClient` when the AppBar currency and the order's disagree — which also fixed the
  client keeping a stale summary after a switch, since the PATCH response now lands in its state.

#### W11 [MED] ~~Order view for frozen/paid orders drops dead lines and recomputes gross at live FX~~ ✅ fixed 2026-08-10
- **Was:** one assembler served quote and receipt alike: a paid-for line vanished when its excursion
  went un-live, and `grossTotal` was re-converted at render-time rates next to the frozen `chargeTotal`.
- **Fixed:** non-CHECKOUT orders take the receipt path — `CartViewAssembler.assembleReceipt` /
  `CartView.ofReceipt` keep every line (card enrichment best-effort; a dead line renders from its
  frozen slug), and `grossTotal` is summed from `FrozenLineGross` — the very snapshot `chargeTotal`
  was computed from, so the two agree by construction. Orders predating the snapshot fall back to the
  old live conversion; the per-line breakdown DETAIL remains a display conversion (only the totals
  are contractual).

#### A12 [LOW] ~~Documented reference-collision retry does not exist~~ ✅ fixed 2026-08-10
- **Was:** the `References` Javadoc promised a collision retry in the use case; `CheckoutCartUseCase`
  drew exactly once, so an `ORD-` collision surfaced as a raw unique-violation 500.
- **Fixed:** `CheckoutCartUseCase.freshReference()` draws up to three times against
  `orders.existsByReference` before minting the order (a catch-around-save retry would trip the
  transaction's rollback-only state, so the pre-check is the safe shape). The unique constraint stays
  as the backstop for the nanosecond check-then-insert window.

#### Organization

#### A13 [MED] External Stripe calls run inside database transactions ✅ Fixed 2026-08-11

> **What landed:** all four sites orchestrate un-transactionally over a `TransactionTemplate` (built from the injected `PlatformTransactionManager`). `InitiatePaymentUseCase` is the three-step version the fix suggested: a pricing transaction (gates + lines + promo re-resolve + credit reserve, all committed — both re-entrant by design), the `openCheckout` in the open, then a narrow freeze transaction that refuses unless the order is still CHECKOUT **at the same `@Version`** it was priced at (an edit in the gap means the session's amount no longer matches) and best-effort-cancels the session on refusal. `ExpireStaleOrder` and `OrderCartRemovalListener` (now `@TransactionalEventListener(AFTER_COMMIT)` — a Stripe hiccup can no longer delay or abort the customer's item removal) collect session refs inside their transactions and cancel after commit; `ReconcilePaidOrderUseCase` gates first, asks Stripe in the open, then settles in a narrow transaction with a webhook-won re-check. The payment-side half (F8) landed the same day.
- **Where:** `cart/internal/order/application/InitiatePaymentUseCase.java:56,65,112`; `ReconcilePaidOrderUseCase.java:42,52`; `ExpireStaleOrdersJob.java:30,35`; `OrderCartRemovalListener.java:36-41`
- **Problem:** `openCheckout`/`clientSecretFor`/`reconcile`/`cancelSession` are network calls to Stripe executed while a DB transaction (and pool connection) is held; `OrderCartRemovalListener` even runs its `cancelSession` inside the *cart-removal* transaction, so a slow Stripe call delays (and a gateway `RuntimeException` would abort) the customer's item removal. Under Stripe latency the Hikari pool (already deliberately small) exhausts.
- **Fix:** Restructure to call the gateway outside the transaction and confine the DB write to a narrow `TransactionTemplate` block (for initiate: gate + compute in tx 1, open session, freeze in tx 2 keyed on `@Version`; for the listeners/jobs: collect ids in tx, cancel after commit e.g. via `@TransactionalEventListener(AFTER_COMMIT)`).
- **Effort:** M

#### A14 [MED] Expiry sweep is all-or-nothing
- **Where:** `cart/internal/order/application/ExpireStaleOrdersJob.java:30-40`
- **Problem:** The whole work list is processed in one transaction: one failing order (e.g. optimistic-lock clash with a concurrently delivered payment webhook) rolls back every expiry in the batch and the run aborts — the same stuck order can starve the sweep run after run. `PaymentReconciliationRunner.java:40-49` already demonstrates the right per-order try/catch + per-order transaction idiom two files away.
- **Fix:** Move `@Transactional` to a per-order `expireOne(UUID)` method and loop with try/catch in the un-transactional sweep.
- **Effort:** S

#### Readability

#### I15 [LOW] Stray import placement, an unused import, and inconsistent JPQL enum literals
- **Where:** `cart/internal/order/infrastructure/OrderJpaRepository.java:1-2`; `cart/internal/order/web/OrderViewAssembler.java:1-2`; `cart/internal/order/web/views/StorefrontOrderView.java:1-2`
- **Problem:** Three files have an import glued directly under `package` before the blank line (an edit artifact); `OrderJpaRepository`'s `OrderStatus` import is entirely unused (the queries reference the enum via FQN strings). Same file mixes bare string literals `'CHECKOUT','AWAITING_PAYMENT'` (line 32) with fully-qualified enum literals (lines 39-52) for the same comparison.
- **Fix:** Normalize imports; pick one JPQL enum style (FQN) for all three queries.
- **Effort:** S

#### Performance

#### I16 [MED] `findStranded` grows without bound → one Stripe API call per historical order at every startup
- **Where:** `cart/internal/order/infrastructure/OrderJpaRepository.java:47-55`; `cart/internal/order/application/ReconcilePaidOrderUseCase.java:52`
- **Problem:** Every EXPIRED/PAYMENT_FAILED order that ever opened a session stays in the reconciliation work list forever (no time cutoff, and a `NOT_PAID` outcome marks nothing). `payments.reconcile` retrieves the session from Stripe *before* consulting the local record (`payment/internal/StripePaymentGateway.java:134-141`), so each startup does one network round-trip per all-time abandoned checkout — linearly slower startups and eventual rate-limiting.
- **Fix:** Add a `created_at > now() − N days` cutoff to `findStranded` (webhooks older than the retention window are unrecoverable anyway) and/or stamp a `reconciled_at` on `NOT_PAID` outcomes so an order is only ever checked once.
- **Effort:** S

#### W17 [LOW] "My orders" list lazy-loads every order's items just to count them
- **Where:** `cart/internal/order/web/OrderStorefrontController.java:171-178`
- **Problem:** `order.items().size()` triggers the lazy `@ManyToMany` per order — N+1 queries each hydrating full cart-item rows (heavy JSON breakdown columns) for a single integer. Bounded by per-customer order counts, but pure waste.
- **Fix:** A scalar `select o.id, count(i)` projection, or a dedicated summary query.
- **Effort:** S

#### D18 [LOW] Assigned UUID + primitive `@Version` makes every insert a merge (select-before-insert)
- **Where:** `cart/internal/order/domain/Order.java:44-54, 140`
- **Problem:** With a client-assigned id and a *primitive* `long` version, Spring Data's `isNew` falls back to id-null detection → new orders go through `em.merge`, issuing a SELECT before every INSERT. Harmless functionally; one avoidable round-trip on the checkout hot path (verify in SQL log).
- **Fix:** Use boxed `Long version` (null until first flush) or implement `Persistable#isNew`.
- **Effort:** S

## Shared & Gateways

### What's already good
- The ACLs are real anti-corruption, not pass-throughs: `CatalogGateway`, `TransferGateway` and `ExcursionRefGateway` translate every foreign enum and DTO into module-owned mirrors (`cart/internal/external/CatalogGateway.java:60-116`), `MarkupGateway`/`PromocodeGateway` confine `supplier.ServiceType`, and failure enums are explicitly re-mapped so exhaustive switches break on upstream changes.
- `References` is a small, correct utility: `SecureRandom`, a look-alike-free 32-symbol alphabet, and honest collision math in the Javadoc (`cart/internal/shared/References.java:12-33`).
- `PaymentsGateway` keeps the command/event asymmetry clean — commands out through the port, outcomes back only as `PaymentEvent`s (`cart/internal/external/PaymentsGateway.java:13-16`).

### Findings

#### Logic & correctness

#### D19 [LOW] Processor-fee currency is modeled as divergent but stripped when settling
- **Where:** `cart/internal/order/application/PaidOrdersAdapter.java:61`; `cart/internal/order/domain/Order.java:106-112, 331-337`
- **Problem:** `Order` stores `processorFeeCurrency` separately and `processorFee()` defends against it differing from `paymentCurrency` — yet the adapter passes `order.processorFee().amount()` into `settle`, which apportions it as if it were in the payment currency. The payment module currently guarantees fee-in-charge-currency (`payment/internal/StripePaymentGateway.java:161`), so this is latent — but the domain model and the math disagree about whether divergence is possible.
- **Fix:** Assert `processorFee().currency() == paymentCurrency` inside `Order.settle` (fail loudly), or drop the separate fee-currency column and lean on the port contract.
- **Effort:** S

#### Organization

#### I20 [MED] `GeographyGateway.PickupInfo` leaks the geography module's `LocationType`
- **Where:** `cart/internal/external/GeographyGateway.java:5, 44`
- **Problem:** The gateway's own Javadoc says it confines the geography view types, but the public `PickupInfo` record exposes `geography.LocationType` directly — the only foreign type crossing an ACL boundary in this module, and every consumer of `PickupInfo` now imports a geography enum.
- **Fix:** Mirror the enum (`PickupKind`) like `CatalogGateway.ExcursionKind` does for the catalog type.
- **Effort:** S

#### I21 [LOW] `Prefill` enum and its mapper duplicated identically in two gateways
- **Where:** `cart/internal/external/CatalogGateway.java:156-163` and `cart/internal/external/ExcursionRefGateway.java:80-87`
- **Problem:** Two identical six-value enums plus two identical `toPrefill` switches; a new prefill source must be added in four places or the switches diverge.
- **Fix:** One shared `Prefill` next to `BookingFields` in the cart root (it is already the module's shared field vocabulary).
- **Effort:** S

#### Readability

#### I22 [LOW] All nine gateways still identify as the booking module's
- **Where:** `cart/internal/external/PaymentsGateway.java:13,18`; same pattern in `CatalogGateway.java:18,25`, `CurrencyGateway.java:9,13`, `CustomerGateway.java:10,14`, `ExcursionRefGateway.java:15,26`, `GeographyGateway.java:13,18`, `MarkupGateway.java:10,14`, `PromocodeGateway.java:12,16`, `TransferGateway.java:14,19`
- **Problem:** Every gateway Javadoc reads "the single place the **booking** module …" and every bean is named `bookingXxxGateway`, though they live in (and serve) the cart module since the split; DTO docs ("the booking module's own view …") repeat it. Actively misleading when navigating the module boundary, and the bean names collide conceptually with `booking/internal/external/CartGateway`'s `bookingCartGateway`.
- **Fix:** Reword to "cart module" and rename beans `cartXxxGateway` (they are only referenced by name in `@Component`, so it's mechanical).
- **Effort:** S

## Queries

### What's already good
- Correct read-side shape: package-private jOOQ repository behind the public `@Queries` facade, one `toRow` mapper for all column mapping, null-safe `enumOf`/`money`/`instant` helpers, dynamic filters built with `noCondition()` (`booking/internal/queries/BookingJooqRepository.java:66-124`).
- A sane default page bound exists (`DEFAULT_LIMIT = 200`, line 39) and `getAll` always orders and limits — no accidental full-table fetch on the default path.
- `BookingFilter`'s builder keeps call sites readable and the Javadoc documents null-means-any semantics precisely (`booking/internal/queries/BookingFilter.java:6-12`).

### Findings

#### Logic & correctness

#### Q23 [LOW] `serviceKind` is a raw string matched against the `dtype` discriminator
- **Where:** `booking/internal/queries/BookingFilter.java:19`; `booking/internal/queries/BookingJooqRepository.java:83-85`
- **Problem:** A typo'd or lowercase kind silently returns an empty list instead of failing; the module already has `BookingEvent.ServiceKind` naming the same three values.
- **Fix:** Type the filter field as an enum (map `.name()` to the column in the repository).
- **Effort:** S

## Module root API

### What's already good
- `BookingEvent` is a model public event API: sealed for exhaustive dispatch, every variant documents its "Reacts:" consumers, convenience constructors stamp `occurredAt`, and payloads deliberately stay small for the `event_publication` column (`booking/BookingEvent.java:9-20`).
- The booking↔cart edge is exactly as designed: thin id-only `OrderEvent.Paid`, data pulled back through the read-only `PaidOrders` port behind `CartGateway` — no cycle, no live-aggregate exposure (`booking/internal/external/CartGateway.java:9-14`).

### Findings

#### Readability

#### D24 [LOW] "Only Confirmed is raised today" is stale in three places
- **Where:** `booking/BookingEvent.java:17`; `booking/package-info.java:14`; `booking/internal/logging/DomainFlowLogger.java:30`
- **Problem:** Sixteen of the seventeen variants are raised now (`booking/internal/domain/Booking.java:154-246`, `ExcursionBooking.java:98-291`), so the "reserved for the roadmap" framing — and the flow logger's "not raised yet" comment excusing its generic `default` branch — misdescribe the module's actual output. Consumers reading the root API will under-subscribe.
- **Fix:** Update the two Javadocs; give the frequently raised variants their own structured log lines in `DomainFlowLogger`.
- **Effort:** S

#### D25 [LOW] `PickupTimeSet` is the one genuinely dead event variant
- **Where:** `booking/BookingEvent.java:98-108`
- **Problem:** Nothing raises it — `SetPickupTimeUseCase` ends up raising `PickupInfoAdded` instead (no `new BookingEvent.PickupTimeSet` anywhere in the module). Two overlapping pickup events in the public API, one of them dead.
- **Fix:** Delete `PickupTimeSet` (or fold its Javadoc into `PickupInfoAdded` if the distinction was intentional and should be implemented).
- **Effort:** S

## Minor items (uncurated)
- A 100%-promo order produces a zero `charge` (`InitiatePaymentUseCase.java:104-106`) which Stripe will reject (`INVALID_AMOUNT`) — there is no free-order completion path; the customer gets an unexplained 422.
- `ApplyPromoUseCase.java:67-70` overwrites `promoCodeId`/`percentage` on every matching line — safe today because a code's percentage is fixed (`promocode/PromoCodeProvider.java:38-39`), but worth a comment or assert so a future per-line percentage doesn't silently take the last line's value for all lines.
- `cart/internal/shared/OwnerType.java:4` `{@link Cart}` and `cart/internal/shared/AreaTransferSnapshot.java:8` `{@link CommercialsRefs}` are broken links (types not imported/in another package); `AreaTransferSnapshot`'s "owned by the booking module" wording is stale post-split.
- `CheckoutCartUseCase.java:82-91`: items held by a status-active order whose clock already lapsed (sweep hasn't run yet) still consume an extension from the budget — arguably the hold was already dead.
- `OrderStorefrontController.checkout` has no idempotency key or double-submit guard at the web layer (compounds A2).
- `PaidOrdersAdapter.java:86-90` resolves the excursion supplier from the *live* card at snapshot time — an excursion unpublished right after payment yields `supplierId = null` (ops re-assign), though the supplier was known at quote time and could be frozen on the cart item.

## Cross-cutting evidence
- **CC-1:** No missing ownership check found in this scope — every `/api/orders/**` endpoint owner-scopes via `findByIdAndOwner`/`findByReferenceAndOwner` + `customerId(actor)` (`cart/internal/order/web/OrderStorefrontController.java:85,96,119,131,142,157,164,174`). Positive data point for the consolidator.
- **CC-2:** Fourth duplicated `ErrorResponse` record and a controller-local `@ExceptionHandler` instead of a module advice (`OrderStorefrontController.java:191-223,244`); `AccessDeniedException` from `customerId` (lines 180-185) falls through to the global handler with no body contract.
- **CC-3:** `BookingJooqRepository.getAll` honours any positive caller-supplied limit with no cap (`booking/internal/queries/BookingJooqRepository.java:56`), and `booking/internal/web/admin/AdminBookingController.java:41-47` feeds it the raw request param; the storefront order list is entirely unpaginated (`OrderStorefrontController.java:171-178`).
- **CC-4:** `orders.version` is added via a `columnDefinition` default hack purely so `ddl-auto=update` can cope (`cart/internal/order/domain/Order.java:52-54`); correctness of the supersede model depends on `order_items` *not* having a unique constraint (`Order.java:127-131`) — nothing but ddl-auto's inference guarantees the join table's actual shape; the booking read side assumes denormalized columns exist (`BookingJooqRepository.java:99-111`) with constraints only in dev `schema.sql`.
- **CC-7:** This scope is comparatively well tested — `PaymentSettlementTest`, `PromoDiscountTest`, `OrderReconcileTest`, `ReconcilePaidOrderUseCaseTest`, `OrderPaymentFulfilmentIntegrationTest`, `CheckoutFlowIntegrationTest`, `BookingQueriesIntegrationTest`, gateway tests (`src/test/java/com/example/demo/cart/...`) — but `ExpireStaleOrdersJob`, `OrderCartRemovalListener`, the supersede flow, and the `InitiatePaymentUseCase` gates have none, and all integration tests are `@SpringBootTest`-shaped.
- **CC-8:** Booking root docs drifted (`booking/BookingEvent.java:17`, `booking/package-info.java:14` — see D24); all nine cart gateways still narrate themselves as the booking module's (see I22).
- **CC-9:** Local analog: the reserved-but-dead `BookingEvent.PickupTimeSet` variant (see D25).

## Notes for the root summary
- Currency module: `ExchangeRateConverter`'s silent unconverted fallback (`currency/internal/queries/ExchangeRateConverter.java:34`) is a dangerous default for any money-moving caller — a strict variant should exist module-side (root cause of A4).
- Payment module: `StripePaymentGateway.reconcile` hits Stripe before consulting the local transaction record (`payment/internal/StripePaymentGateway.java:134-147`) — pairs badly with the unbounded stranded-order work list (I16); also consider recording refunds so reconciliation can detect them (A3).
- A platform-wide idempotency-key convention for money-moving POSTs (`/checkout`, `/{id}/payment`) would close the double-submit class generically (A2).
