package com.example.demo.iam;

import java.util.UUID;

/** Coordinates customer-profile provisioning with IAM account deletion. */
public interface CustomerRegistrationGuard {

    /**
     * Lock the account until the caller's transaction completes.
     * Return true only for an existing, non-deleted customer.
     * The caller must create the profile in that same transaction.
     */
    boolean lockExistingCustomer(UUID accountId);
}
