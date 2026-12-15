package com.example.demo.favorites.internal.domain;

/**
 * Who liked an excursion. A like is open to <strong>any</strong> storefront visitor, so this spans every
 * principal kind: a {@link #GUEST} (identified only by a guest id carried in the guest token) and the three
 * signed-in roles. Stored as the enum name in {@code customer_favorites.user_role}.
 */
public enum LikerKind {
    GUEST,
    CUSTOMER,
    SUPPLIER,
    ADMIN
}
