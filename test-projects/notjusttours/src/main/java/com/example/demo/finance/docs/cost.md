# Cost — design facts

Facts the model must respect, decided 2026-08-09.

1. **Cost is per SERVICE, never per booking.** A two-ride transfer owes two companies, possibly in two
   currencies — a booking-level figure would be a rate somebody invented. One `Cost` row per trip/ride
   (`service_id` unique), each carrying its supplier and the amount in the **supplier's own currency**.

2. **The booking must be CLOSED before its costs can be paid.** Closing is what makes the figures final —
   `FulfilmentEvent.BookingClosed` mints the costs (PAYABLE); reopening voids them; re-closing revives the
   same rows with the fresh figures (moment-guarded against out-of-order redelivery, like the event's
   `closedAt`).

3. **Starting a payment BLOCKS the booking — permanently.** Step one of the two-step flow calls
   fulfilment's public `FulfilmentGateway.blockForPayment` synchronously for every touched booking, and it
   refuses anything not CLOSED — so by the time money moves at the bank, nothing can change the figures it
   was computed from. `BLOCKED` is terminal by decision: no move leads out of it, ever.

4. **The REAL cost is what leaves the EUR account, known only at payment time.** The supplier is paid in
   their currency, the account is EUR, and the rate floats until the money moves — so `Cost.paid_eur` is a
   recorded fact from the bank, never computed from a rate table. Step two (`SupplierPayment`) records the
   transfer: the supplier-currency amount is **checked** (must equal the covered costs to the cent), the
   EUR amount is the **fact**, allocated per service pro-rata (largest remainder, sums exactly).

5. **One transfer = one supplier + one currency.** Never mixed; the selection is refused otherwise, at
   start time already — discovering it at recording time would be after the money moved.

## The shape

- `Cost` lifecycle: **PAYABLE** (booking closed) → **IN_PAYMENT** (bookings blocked, transfer underway) →
  **PAID** (`paid_eur` + `supplier_payment_id` recorded). Side exit **VOIDED** (booking reopened before
  payment started; revived on re-close).
- `SupplierPayment` (`finance_supplier_payments`): the transfer as the bank shows it — external
  transaction id (unique), supplier, supplier-currency amount, the EUR that left, when, recorded by whom.
- Admin surface: `GET /api/admin/finance/costs?status=&supplierId=`,
  `POST /costs/start-payment {costIds}`, `POST /supplier-payments {transactionId, amount, amountEur,
  paidAt, costIds}`.
