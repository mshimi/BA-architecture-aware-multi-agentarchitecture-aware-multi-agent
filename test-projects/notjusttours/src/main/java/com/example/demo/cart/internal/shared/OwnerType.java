package com.example.demo.cart.internal.shared;

/**
 * Who owns a {@link Cart}: an anonymous {@link #GUEST} (keyed by the guest id from their guest token) or a
 * signed-in {@link #CUSTOMER} (keyed by the iam user id). Admins and suppliers have no cart.
 */
public enum OwnerType {
    GUEST,
    CUSTOMER
}
