package com.example.demo.admin.internal.domain.auditlog;

/**
 * What a trail entry says was done. One constant per audited act — the column is a checked varchar, so
 * every added constant needs a migration widening {@code audit_entries_action_check} in the same commit.
 *
 * <p>The v1 set follows {@code docs/features/audit-log.md} §5: access management, the money moves an
 * operator authorises (finance payouts, credit administration), and fulfilment's freeze/restate/cancel
 * acts. Deferred sources (iam state changes, catalog publishes, supplier validation, reference-data
 * toggles) get their constants when their producers carry an actor worth recording.
 */
public enum AuditAction {

    // access management — the admin module's own events
    ADMIN_PROVISIONED,
    ADMIN_PERMISSIONS_CHANGED,
    ADMIN_REVOKED,

    // finance — money leaving or being restated with a supplier
    PAYOUT_RECORDED,
    SUPPLIER_PAYMENT_RECORDED,
    ADJUSTMENT_ENTERED,
    ADJUSTMENT_CANCELLED,

    // credit — the customer-money moves an operator authorises
    CREDIT_GRANTED,
    CREDIT_CASHED_OUT,
    CREDIT_ACCOUNT_BLOCKED,
    CREDIT_ACCOUNT_UNBLOCKED,
    PAYOUT_REQUEST_DECIDED,

    // fulfilment — freezes, restatements and admin cancellations
    BOOKING_BLOCKED,
    BOOKING_REOPENED,
    MONEY_ADJUSTED,
    MONEY_OWED,
    TRIP_CANCELLED,
    RIDE_CANCELLED,

    // Permanent cleanup of unused, unverified customer accounts.
    CUSTOMER_CLEANUP_CONFIRMED,
    UNVERIFIED_CUSTOMER_DELETED
}
