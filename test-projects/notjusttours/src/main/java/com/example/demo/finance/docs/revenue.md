# Revenue — design facts

Facts the model must respect, collected before the design settles.

1. **The customer pays through Stripe, in different currencies.** What the customer was charged is not
   necessarily denominated in the business's reporting currency — a Revenue must carry the paid amount
   with its currency, not a bare number.

2. **The money is collected manually from Stripe to the company account, in EUR.** So there are two
   distinct moments with two distinct amounts: what Stripe captured (any currency, fact 1) and what
   actually arrived on the company account (EUR, later, human-triggered). A Revenue is not "collected"
   just because Stripe charged the card — and the EUR amount that arrives is a fact recorded at
   collection time, not something computed from a rate.

3. **One transfer covers many bookings.** The collection is therefore its own thing, not a field on
   Revenue: one EUR lump arrives and many bookings' revenue is settled by it. Open design question:
   how the lump is attributed back to individual bookings (per-booking amounts vs the lump staying
   whole with Revenues merely pointing at it).

4. **Revenue is not tied to the booking's lifecycle (decided 2026-08-09, superseding the earlier
   close-driven design).** Stripe collects the money the moment the order is paid, so the revenue
   exists from booking creation — closing, reopening or blocking a booking changes nothing about a
   charge already made. Close/block matters only to the **cost** side (supplier money is final at
   closing). No booking-blocking, no VOIDED state, no reopen handling on revenue.

5. **A manual Stripe payout cannot select charges** (verified in Stripe docs, 2026-08-09): it is an
   amount drawn from the available balance, and Stripe keeps no link between a manual payout and the
   charges it drains — payout reconciliation reports exist only for automatic payouts. Our system is
   therefore the only place that link exists.

6. **Refunds: only real cash movements touch revenue.** A cancellation refunded as store credit moves no
   cash — the charge still lands in the bank, the revenue stays collectable, the credit module carries
   the liability. A real Stripe refund (e.g. credit cashed out via `POST /api/admin/payments/refunds`)
   does leave the balance, and Stripe keeps its fee — so the booking's collectable EUR shrinks and a
   full refund leaves a small negative. Revenue records these off `PaymentEvent.Refunded`
   (deduplicated per `refundRef`); collectable = net EUR − refunds, signed.

   **Dashboard-made refunds (closed 2026-08-10, half automatically):** a refund made in the Stripe
   dashboard arrives with no booking on it — Stripe knows the charge, so the order, never the
   booking. The webhook now publishes a `Refunded` naming only the order (`refundRef =
   "stripe:<refund-id>"`) beside the `PAYMENT_MISMATCH` ops alert. Where the order has exactly ONE
   revenue, it reflects automatically. **Runbook for the rest:** several bookings under one order
   means splitting the lump is a decision — the alert is that queue; the operator re-records the
   split through the admin refund command (one `Refunded` per booking, each with its own
   `refundRef`), and the `stripe:` entry stays unattributed by design. EUR figure: carried when the
   charge was in EUR; otherwise the refund is recorded without one and the accountant fills it from
   the balance transaction when reconciling.

7. **The EUR settlement facts already exist in the payment module.** Per charge,
   `payment_transactions` stores what Stripe reported: gross / fee / net in EUR, the settlement
   currency and the exchange rate (verified against the dashboard to the cent, 2026-08-09). The
   booking deliberately keeps only the charge-currency view — Revenue takes its EUR figures from
   payment, keyed by the booking's `paymentId` (the checkout-session id), and never computes FX.

## The shape this implies

- Revenue lifecycle is two states: **COLLECTABLE** (created on `BookingCreated`; the money sits at
  Stripe) → **COLLECTED** (the accountant recorded the transfer that brought it home). The
  accountant's whole job on revenue is marking what landed.
- A **Payout** records one manual transfer as the bank shows it: the external transaction id
  (unique), the EUR amount that arrived, and when. Revenues point at it (`payout_id`) — "received
  with transaction X, covering bookings A, B, C" is the payout row plus its revenues.
- Each revenue carries the Stripe transaction identity (orderId + ORD-reference + cs\_/pi\_ ids +
  payment method) so the accountant can match dashboard ↔ system without guessing; one transaction
  is order-level and covers every revenue of that order.
