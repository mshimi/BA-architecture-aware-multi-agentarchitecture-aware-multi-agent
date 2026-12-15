package com.example.demo.admin.internal.domain.admin;

/**
 * Whether an {@link Admin} record stands. {@link #REVOKED} rows are kept, not deleted: they say who was an
 * administrator, until when, and by whose hand it ended — which is the record's value once the access is gone.
 * A revoked admin can be re-instated (promoted again), reusing the same row.
 */
public enum AdminStatus {
    ACTIVE,
    REVOKED
}
