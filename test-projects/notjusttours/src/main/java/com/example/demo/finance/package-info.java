/**
 * The {@code finance} module: the money ledgers behind fulfilment — what a booking earns (revenue, recognised
 * when the service is delivered), what it costs (the supplier's share, settled through supplier payments and
 * adjustments), and the reports the admin finance screens read. Listens to fulfilment's booking lifecycle;
 * exposes admin read/write endpoints under {@code internal/web}. See {@code docs/revenue.md},
 * {@code docs/cost.md} and {@code docs/supplier.md} for the ledger designs and their open questions
 * (payout attribution across bookings is the recorded one).
 */
package com.example.demo.finance;
