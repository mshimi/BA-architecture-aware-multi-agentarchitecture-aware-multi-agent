package com.example.demo.geography.internal.web;

import com.example.demo.security.UserRole;

/**
 * The acting admin's display identity for {@code createdBy} audit fields — email when the token carries
 * one, else the user id. One place instead of the six per-controller {@code createdBy(Jwt)} copies the
 * controllers had before switching to {@code @CurrentAdmin} (W5).
 */
final class Admins {

    private Admins() {
    }

    static String createdBy(UserRole.AdminRole admin) {
        return admin.email() != null ? admin.email() : admin.id().toString();
    }
}
