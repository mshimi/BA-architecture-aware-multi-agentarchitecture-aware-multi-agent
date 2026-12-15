package com.example.demo.finance.internal.domain.cost;

/**
 * Where one service's supplier money stands. Unlike revenue, cost follows the booking's lifecycle: the
 * figures are only final when the booking closes, and once payment starts the booking is blocked so nothing
 * can move under money already on its way.
 */
public enum CostStatus {

    /** The booking closed with final figures — the supplier can be paid. */
    PAYABLE,

    /** The accountant started paying — the booking is blocked in fulfilment; the transfer is underway. */
    IN_PAYMENT,

    /** The money left the account — the real EUR cost is recorded. */
    PAID,

    /** The booking reopened before payment started — this cost must not be paid. Closing again revives it. */
    VOIDED
}
