# Supplier account — design facts

Decided 2026-08-09.

1. **A signed ledger per supplier.** One entry = one correction: **positive** means we owe the supplier
   more (a booking was paid to them wrongly and must be paid again), **negative** means they owe us (a
   complaint on a delivered trip that they have to bear). Every entry says **why** (`reason`, written for
   whoever reads the payment breakdown later) and, where it is about one service, **which**
   (`serviceId` + `serviceType` TRIP/RIDE, plus the booking reference for the reader).

2. **Where a correction belongs depends on the booking's state.**
   - **OPEN** — the reservation team adjusts the booking's cost directly in fulfilment. Not this ledger.
   - **CLOSED** — both are possible, but prefer reopen → fix → re-close: nothing is paid yet, and the
     figures should live on the booking.
   - **BLOCKED** — this ledger is the only way. The freeze is terminal (money moved against the
     figures), so fulfilment refuses every change; the correction goes on the supplier's account.

3. **Entries settle by riding along with a `SupplierPayment`.** The accountant explicitly selects which
   open entries join a batch (`adjustmentIds` on `POST /supplier-payments`); same supplier, same currency
   as the batch, or refused. The strict sum check becomes signed: transfer amount = Σ costs + Σ selected
   adjustments, to the cent — and must be positive (`NothingToTransfer` otherwise: hold a deduction back
   for a later batch).

4. **The EUR effect is recorded at settlement, signed.** The entered EUR-that-left spreads across costs
   AND adjustments signed pro-rata (largest-remainder, sums exactly): costs get `paid_eur`, adjustments
   `settled_eur`. A deduction therefore carries a negative EUR effect — the account's real relief.

5. **Wrong entries cancel while OPEN** (`CANCELLED`, kept for audit). A settled entry moved money and
   stands forever; correcting it takes a counter-entry with the opposite sign.

## Surface

- `GET  /api/admin/finance/suppliers/{supplierId}/adjustments?status=OPEN`
- `POST /api/admin/finance/suppliers/{supplierId}/adjustments` — `{amount (signed), currency, reason,
  serviceId?, serviceType?, bookingReference?}`
- `POST /api/admin/finance/suppliers/{supplierId}/adjustments/{id}/cancel`
- `POST /api/admin/finance/supplier-payments` — now takes optional `adjustmentIds` next to `costIds`.
