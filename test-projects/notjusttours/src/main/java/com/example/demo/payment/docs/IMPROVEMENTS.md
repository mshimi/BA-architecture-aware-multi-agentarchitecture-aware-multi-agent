# payment — Module Improvement Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 13 files reviewed (11 main + 2 tests) · docs-only review, no code changed_
_Scope: `payment/` root (PaymentGateway, PaymentEvent, package-info) + `payment/internal/` (flat) + `src/test/java/com/example/demo/payment/`_

## Purpose

Payment turns an order's frozen amount into a Stripe **embedded** Checkout Session and reports the outcome. The cart/order module calls in through the `PaymentGateway` SPI port (via its `cart/internal/external/PaymentsGateway` ACL); the outcome flows back as `PaymentEvent.Succeeded/Failed`, consumed by `cart/internal/order/application/OrderPaymentListener`. `StripeWebhookController` (signature-verified, CSRF-exempt `POST /api/public/payments/stripe/webhook`) is the source of truth for "paid"; `PaymentTransaction` is the per-session audit/idempotency record, enriched with the real Stripe settlement (fee/net/card/raw JSON).

## Current-state map

```
payment/
├─ PaymentGateway.java        — SPI port: createCheckoutSession / cancelSession / clientSecretFor / reconcile; Result-based; no Stripe types leak
├─ PaymentEvent.java          — sealed Succeeded(fee) / Failed(reason)
├─ package-info.java          — accurate (rare; see CC-8 note)
└─ internal/                  — FLAT: no application/domain/infrastructure/web layering
   ├─ StripeConfig.java              — instance-based StripeClient bean, explicit connect/read timeouts
   ├─ StripePaymentGateway.java      — session create (minor-unit conversion, metadata, per-order idempotency key), cancel, reconcile
   ├─ StripeWebhookController.java   — @Transactional webhook: completed/async_succeeded/expired/async_failed/charge.updated
   ├─ StripeSettlementReader.java    — PaymentIntent + balance-transaction read; fee-in-charge-currency derivation
   ├─ StripeSettlement.java          — @Embeddable settlement snapshot incl. raw PaymentIntent JSON
   ├─ ProcessorFees.java             — modelled 2.9% + 0.30 fallback fee
   ├─ PaymentTransaction.java        — entity: PENDING → SUCCEEDED/FAILED/CANCELLED, one-shot settle, @Version guard
   └─ PaymentTransactionRepository.java — Spring Data JpaRepository used directly (no domain port/adapter)
Tests: StripeWebhookControllerTest, StripePaymentGatewayTest — real unit tests (mocked SDK, real HMAC signatures).
```

## Top priorities

1. **F1 [HIGH]** ✅ **Fixed 2026-07-26** (this summary line was stale — see the finding below): a paid session with a missing/terminal local transaction now logs at ERROR, publishes `PaymentEvent.Unreconciled`, and lands as a `PAYMENT_MISMATCH` admin notification; `cancelSession` expires at Stripe before settling locally.
2. **F2 [MED]** ✅ **Fixed 2026-08-10** — when the settlement read fails, the webhook (and the reconcile sweep) now settle with `StripeSettlement.intentOnly(session.getPaymentIntent())`, so the `charge.updated` enrichment can always find the row and replace the estimated fee. Unit-tested (`aFailedSettlementReadStillRecordsThePaymentIntentId`).
3. **F4 [MED]** ✅ **Closed 2026-08-10** (inbound half landed; outbound landed 2026-08-03) — `charge.refunded` mirrors the charge's cumulative `amount_refunded` onto the transaction (`refunded_amount`/`refunded_at`, SET semantics → redelivery-safe); `refund.created` distinguishes origin by the `refund_ref` metadata the admin command stamps: a commanded refund passes in silence (its ledger settled on the command's own `PaymentEvent.Refunded`), a dashboard-made one raises `PaymentEvent.Unreconciled("dashboard-refund")` → the `PAYMENT_MISMATCH` admin notification. `charge.dispute.created` raises `Unreconciled("dispute")`. Lookup is by settlement payment-intent id (reliable since F2) with an `order_id`-metadata fallback for pre-F2 rows. Four new webhook unit tests. **Second half (same day, later):** beside the alert, a dashboard refund with a known transaction now ALSO publishes `PaymentEvent.Refunded` naming only the ORDER (`refundRef = "stripe:<refund-id>"`, booking blank, EUR carried when the charge was EUR) — finance reflects it automatically where the order has exactly one revenue; the multi-booking split remains the alert's runbook (see `finance/docs/revenue.md` §6).
4. **F8 [MED]** ✅ **Fixed 2026-08-11** — the webhook lost its method-level `@Transactional`: each handler wraps only its DB work in a narrow `TransactionTemplate` block, every Stripe read happens with no pool connection held, and the webhook's settlement read runs under its own `stripe.webhook-read-timeout-ms` (default 5 s — inside Stripe's delivery patience; a timeout falls back to `intentOnly` + the F2 `charge.updated` enrichment). `reconcile` got the same reorder (Stripe first, narrow settle transaction with a webhook-won re-check). The cart-side half (A13) landed the same day — see `cart/docs/order-shared.md`.
5. **F3 [MED]** ✅ **Fixed 2026-08-11** — the idempotency key is `"checkout-session:" + orderId + ":" + unitAmount`: an identical retry still dedupes at Stripe, an edited order gets a fresh key instead of a 24 h `idempotency_error` wedge. Tested (same key twice, fresh key on a changed amount).

**2026-08-10, refund persistence (credit gap 3):** every refund now leaves a durable row —
`PaymentRefund` / `payment_refunds` (`refund_ref` unique, provider id, session, order, booking, amount,
`actual_eur`, status `COMMANDED` → `CONFIRMED`, created/confirmed stamps). `refund(...)` writes it in the
same transaction as the Stripe call (idempotent per ref); the webhook's own-echo branch stopped discarding
`refund.created` and now CONFIRMS the row off `Refund.getStatus()` (`succeeded`/`pending` confirm;
`failed`/`canceled` stay `COMMANDED`, loudly); a dashboard refund gets its own row under `stripe:<id>`,
already confirmed. New public port `PaymentGateway.refundFor(refundRef)` — what credit's cash-out verifies
against before it marks a lot paid. **Bonus cap fix:** the refund guard now checks
`amount ≤ charged − refundedAmount` (it checked the full charge, so a second partial refund could overdraw
and fail only at Stripe). Tested in `StripePaymentGatewayRefundTest` (row written, replay no-dup, cap both
sides) and `StripeWebhookControllerTest` (echo confirms, failed echo does not, dashboard row).

## What's already good

- **Webhook security is genuinely solid**: fail-closed on a blank `stripe.webhook-secret` (`StripeWebhookController.java:62-66`, unit-tested at `StripeWebhookControllerTest.java:98-106`), real HMAC verification via `Webhook.constructEvent` with the SDK's default 5-minute timestamp tolerance, and the amount is **never** taken from the webhook payload — settlement is keyed by session id against the locally recorded `PaymentTransaction` amount.
- **Idempotent redelivery by design**: the one-shot `settle(...)` guard (`PaymentTransaction.java:88-95`) plus the `@Version` optimistic lock (`PaymentTransaction.java:43-45`) make concurrent/duplicate webhook deliveries safe; `StripeWebhookControllerTest.java:109-117` proves the no-op.
- **Money handled at the right edge**: major→minor unit conversion normalizes scale first with explicit `HALF_UP` (`StripePaymentGateway.java:63-67`, avoiding `longValueExact()` blowing up), the fee is derived in the charge currency with a documented cross-currency divide (`StripeSettlementReader.java:86-100`), and `ProcessorFees.estimate` is capped at the amount.
- **Honest trade-off documentation**: the "alternative not taken" note on `charge.updated` (`StripeWebhookController.java:105-116`) is the kind of decision record most codebases lack; `package-info.java` matches the implementation.
- **Tests are real unit tests** (mocked `StripeClient`, hand-built signed payloads) in a codebase that otherwise leans on `@SpringBootTest` (CC-7) — a positive deviation.

## Findings

### Logic & correctness

#### F1 [HIGH] A paid session with a non-PENDING (or missing) local transaction is swallowed with zero trace ✅ Fixed 2026-07-26

> **What landed:** a new public `PaymentEvent.Unreconciled(orderId, sessionId, reason, occurredAt)` — the "money moved but we cannot account for it" outcome. `onPaid` now switches exhaustively on the transaction's status instead of returning early: `PENDING` settles as before, `SUCCEEDED` stays a silent idempotent no-op (Stripe redelivery), and `CANCELLED`/`FAILED` — plus the no-local-record case — log at ERROR and publish the alert. The order id is recovered from the session's `order_id` metadata when there is no local row to read it from. `reconcileTx`'s `FAILED/CANCELLED` branch does the same, so its "needs ops review" Javadoc finally produces the review signal.
>
> The alert reaches a human: `notification` gained `AdminEventType.PAYMENT_MISMATCH`, `AdminPayload.PaymentMismatch`, `RegisterAdminNotificationUseCase.paymentMismatch` and a `PaymentAdminListener` subscribed to the single variant (not the whole sealed family, per the root README's listener-narrowing note). `V3__admin_notification_payment_mismatch.sql` widens the generated `admin_notifications.type` check constraint.
>
> `cancelSession` was hardened too (the "optionally" half): it now expires the session **at Stripe first** and settles the local record afterwards, so the window where the local row says CANCELLED while the checkout is still payable is closed for everything but an in-flight payment. A failed expire is logged at WARN rather than DEBUG — that session is precisely the one that can still be paid.
>
> Tests: three new cases in `StripeWebhookControllerTest` (cancelled-then-paid raises the alert and does **not** overturn the local status; no-local-record recovers the order id from metadata; an unpaid session raises nothing).
>
> **Not covered here:** the customer is still not refunded automatically — that needs F4 (refund webhooks), which is a separate finding. This makes the loss visible and actionable, which was the finding.
- **Where:** `payment/internal/StripeWebhookController.java:92-95`, `payment/internal/StripePaymentGateway.java:170-183` and `:165-166`
- **Problem:** `cancelSession` settles the local record to `CANCELLED` *before* asking Stripe to expire the session, and swallows a failed expire call (`StripePaymentGateway.java:178-182`). A customer with the embedded checkout still mounted can then complete payment; the resulting `checkout.session.completed` finds `status != PENDING` and returns silently (`StripeWebhookController.java:93-95`) — no event, no log, no ops signal. The reconcile path also maps `FAILED/CANCELLED` to `NotPaid` silently (`StripePaymentGateway.java:166`); only its Javadoc says "needs ops review", but nothing ever produces that review signal. Same for a paid session with **no** matching row (`ifPresent` at line 92): acknowledged 200, invisible. Money is taken with no fulfilment and no record of the mismatch anywhere.
- **Fix:** in `onPaid`, when `payment_status=paid` but the tx is missing or terminal-non-SUCCEEDED, `log.error` and raise an ops notification (the notification module exists); in `reconcileTx`, log the paid-but-terminal mismatch at ERROR. Optionally harden `cancelSession` to settle `CANCELLED` only after the Stripe expire succeeds (re-checking the session status when it fails).
- **Effort:** S

#### F2 [MED] Fee enrichment is permanently lost when the initial settlement read fails
- **Where:** `payment/internal/StripeWebhookController.java:96-98` and `:123`, `payment/internal/StripeSettlementReader.java:73-77`
- **Problem:** `readSettlement` returns `null` on any failure; `settleSucceeded(null)` stores no settlement, so `payment_intent_id` is never recorded — even though the id was available in the webhook (`session.getPaymentIntent()`, line 96). The later `charge.updated` enrichment looks the transaction up via `findBySettlementPaymentIntentId` (`StripeWebhookController.java:123`, `PaymentTransactionRepository.java:12`) and can therefore never match: exactly the transactions that most need enrichment (transient read failure → estimated fee) are unreachable, and the estimate becomes permanent in the audit record.
- **Fix:** when `readSettlement` returns `null`, settle with a minimal `StripeSettlement.builder().paymentIntentId(session.getPaymentIntent()).build()` so the `charge.updated` lookup can still find and enrich the row.
- **Effort:** S

#### F3 [MED] Per-order Stripe idempotency key can wedge payment for an editable order for 24 h
- **Where:** `payment/internal/StripePaymentGateway.java:105-107`
- **Problem:** the key is `"checkout-session:" + orderId`, stable forever. If the first create succeeds at Stripe but the local transaction rolls back (order stays `CHECKOUT`, still editable), and the customer changes the cart/promo before retrying, the retry sends the same key with **different params** — Stripe answers with an `idempotency_error` for the key's ~24 h lifetime, surfaced only as `GATEWAY_ERROR`. The order becomes unpayable until the key expires.
- **Fix:** include a varying discriminator in the key (e.g. the charge amount in minor units, or the freeze attempt timestamp): `"checkout-session:" + orderId + ":" + unitAmount` — identical retries still dedupe, changed retries get a fresh key. Alternatively catch Stripe's idempotency error and retry once with a suffixed key.
- **Effort:** S

#### F4 [MED] Refunds and disputes are entirely unhandled
- **Where:** `payment/internal/StripeWebhookController.java:76-83`
- **Problem:** the event switch handles only the four checkout-session lifecycle events plus `charge.updated`. `charge.refunded`, `refund.*` and `charge.dispute.*` fall into the ignore branch — yet the system explicitly anticipates ops refunds (`cart/internal/order/application/OrderPaymentListener.java:50-51` logs "needs ops refund review"). A refund issued in the Stripe dashboard never reflects locally: the `PaymentTransaction` stays `SUCCEEDED` with its full fee/net, and downstream sales/finance figures silently overstate revenue.
- **Fix:** at minimum handle `charge.refunded`: record the refund on the settlement (amount, refund id) and publish a `PaymentEvent.Refunded` for booking/finance to react to (or, as an interim, raise an ops notification). Disputes can start as a logged ops notification.
- **Effort:** L (crosses into booking/finance for the event consumers)

### Organization

#### F5 [LOW] Flat-layout verdict: fine at this size — but the webhook controller carries application-layer responsibilities
- **Where:** `payment/internal/` (whole package), `payment/internal/StripeWebhookController.java:59-61`, `payment/internal/PaymentTransactionRepository.java:7`
- **Problem:** the module deviates twice from house conventions: (a) no `application/domain/infrastructure/web` split, and (b) a Spring Data `JpaRepository` used directly instead of a domain port + adapter. At 8 internal files the flat layout is honestly the right call — layers would add ceremony without insight, and the module's real port abstraction is `PaymentGateway` at the root. What *does* strain is the web layer owning orchestration: `@Transactional` sits on a `@RestController` method (`:60`) that loads the entity, calls Stripe, mutates state and publishes events — everywhere else transaction boundaries live in `@UseCase` classes. When F4 (refunds) lands, this controller becomes the module's biggest class.
- **Fix:** keep the flat layout and note the deviation in `package-info.java`; extract the event-type handling (`onPaid`/`onFailed`/`onChargeUpdated`) into a package-private `SettlePayment`-style application service holding `@Transactional`, leaving the controller with verify-signature → dispatch.
- **Effort:** M

### Readability

#### F6 [LOW] Dead request fields and a comment that contradicts the code
- **Where:** `payment/PaymentGateway.java:56-57`, `payment/internal/StripePaymentGateway.java:81-84` vs `:93`
- **Problem:** `Request.cancelUrl` is never used (embedded mode has only `return_url`, line 84) yet every caller must fabricate one (`cart/internal/order/application/InitiatePaymentUseCase.java:110`). `Request.payUntil` is also unused: the comment at lines 81-83 says "We omit `expires_at` and let ExpireStaleOrdersJob cancel the session at payUntil", but line 93 *does* set `expires_at` to a hard-coded now+30 min — silently duplicating `InitiatePaymentUseCase.PAY_MINUTES`; if the pay window ever changes, Stripe's session expiry and the order's `payUntil` drift apart.
- **Fix:** drop `cancelUrl` from the port; derive `setExpiresAt` from `request.payUntil()` (clamped to Stripe's 30-min minimum) and fix the stale comment.
- **Effort:** S

#### F7 [LOW] PaymentEvent Javadoc references a stub gateway that no longer exists
- **Where:** `payment/PaymentEvent.java:21-24`
- **Problem:** "the real Stripe integration reads it from the charge's balance transaction; **the stub models it**" — there is no stub `PaymentGateway` implementation in the codebase anymore (the modelled fee now lives in `ProcessorFees` as a fallback, not a stub gateway).
- **Fix:** reword to describe the real fallback: "read from the balance transaction, falling back to a modelled estimate (`ProcessorFees`) when the read fails".
- **Effort:** S

### Performance

#### F8 [MED] Stripe HTTP reads inside the webhook DB transaction, with a read timeout longer than Stripe's delivery window
- **Where:** `payment/internal/StripeWebhookController.java:60` + `:96`, `payment/internal/StripeConfig.java:25`
- **Problem:** `@Transactional webhook(...)` means `settlementReader.readSettlement` (a Stripe `PaymentIntent` retrieve) runs while a pool connection is held. The default read timeout is 30 s (`stripe.read-timeout-ms:30000`) — beyond Stripe's ~10 s webhook response expectation, so one slow read produces: connection held 30 s, Stripe times out and redelivers, the redelivery blocks on the row/pool, and the deliberately small Hikari pool drains under any burst. `reconcile` (`StripePaymentGateway.java:133-148`) has the same shape but runs from a startup sweep, where it's tolerable. The cart-side review flagged the sibling pattern (`cart/docs/order-shared.md:95`) — this is the payment-side half.
- **Fix:** settle-and-publish first using the estimate inside the short transaction, then enrich the settlement outside it (the `charge.updated` path already exists for late enrichment — F2 makes it reliable); or at minimum drop the webhook path's read timeout to ~5 s so the transaction can't outlive Stripe's delivery window.
- **Effort:** M

### Security

#### F9 [LOW] Full raw PaymentIntent JSON (billing PII) retained indefinitely in `raw_response` ✅ Fixed 2026-08-11

> **What landed:** `RawResponseRedaction` strips the PII subtrees (`billing_details`, `customer`, `shipping`, `receipt_email`, `receipt_url`, plus stray `email`/`name`/`phone`/`address` keys) recursively before the payload is stored — fail-closed: unparseable JSON is replaced by a sentinel, never stored raw. The ids/amounts columns keep the audit facts. History gets the same treatment from the nightly `RawResponsePiiRedactionJob` (03:50 Cairo, 200 rows/run — empties once, then no-ops).
- **Where:** `payment/internal/StripeSettlement.java:68-70`
- **Problem:** the raw `PaymentIntent` JSON (billing name/email/address, receipt URL, card metadata) is stored as `text` on every successful payment with no retention or minimization policy. It's a fine audit record, but it's PII duplicated outside Stripe forever, and `receipt_url` is a live, unauthenticated link.
- **Fix:** keep the ids/amounts columns (already extracted) and either drop `raw_response`, prune it after a retention window, or strip the billing-details subtree before persisting.
- **Effort:** S

## Cross-cutting items affecting this module

- **CC-4 (schema management):** `payment_transactions` lives in hand-maintained `src/main/resources/db/create.sql:45` (jOOQ source — keep in sync by hand); the `@Version` column needs a `columnDefinition = "bigint default 0"` hack purely because of `ddl-auto=update` (`payment/internal/PaymentTransaction.java:43-45`). Also schema-sensitive: `PaymentEvent.Succeeded` (`payment/PaymentEvent.java:25`) serializes orderId + a ~66-char live Stripe session id + `Money` + `Instant` — ~210-240 chars, uncomfortably close to `event_publication.serialized_event`'s varchar(255) cap; a field rename or added field overflows it.
- **CC-6 (committed dev secrets):** manifests here — `src/main/resources/application-dev.properties:33-34` holds a real Stripe TEST secret key and webhook signing secret consumed by `payment/internal/StripeConfig.java:23` and `StripeWebhookController.java:48`. Canonical evidence and remediation live in `security/docs/README.md:114`.
- **CC-7 (test shape):** positive deviation — both payment tests are true unit tests with mocked SDK and real HMAC signatures. Gaps: no test for `charge.updated` enrichment, `cancelSession`, or the metadata builder's 40-line/500-char caps (`payment/internal/StripePaymentGateway.java:190-225`).

## Notes for the root summary

- Zero-charge orders (100 % promo) cannot complete checkout: `cart`'s `InitiatePaymentUseCase.java:105-106` clamps the charge to 0 and the gateway then rejects it as `INVALID_AMOUNT` — the cart module needs a skip-payment path for zero totals (cart-module concern).
- The cart side already tracks its half of the Stripe-call-inside-transaction pattern (`cart/docs/order-shared.md:95`); F8 here is the payment-side half — worth fixing together.
