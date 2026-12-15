package com.example.demo.iam.internal.domain.user;

import com.example.demo.iam.SignupSource;

/**
 * Who created a {@code User} account — distinct from {@link SignupSource} (the identity provider used).
 */
public enum SignupInitiator {

    /** Self-registered by the user. */
    SELF,

    /** Created by an administrator on the user's behalf. */
    ADMIN
}