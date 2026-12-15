/**
 * The {@code User} aggregate — the core identity/account, including admin staff.
 *
 * <p>An admin is simply a {@code User} with {@link com.example.demo.iam.Role#ADMIN}, not a separate
 * aggregate. Root: {@code User} (email, password hash, role, signup source, profile fields, activation
 * / verification flags, audit timestamps). Owns, and is the only way to reach: OAuth
 * {@code AuthProvider} links, the {@code TwoFactorAuth} credential (TOTP secret + backup codes), the
 * {@code TravelPreferences} / {@code NotificationPreferences} value objects.
 */
package com.example.demo.iam.internal.domain.user;