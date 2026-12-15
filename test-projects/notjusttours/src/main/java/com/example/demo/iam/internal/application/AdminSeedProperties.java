package com.example.demo.iam.internal.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Bootstrap-administrator credentials, bound from {@code app.seed.admin.*} (supplied per environment as
 * {@code SEED_ADMIN_EMAIL} / {@code SEED_ADMIN_PASSWORD} — see {@code application.properties}). Both blank
 * is the committed default and switches seeding off entirely; the password itself is never committed.
 *
 * @param email     the administrator's sign-in email; blank disables seeding
 * @param password  the administrator's plaintext password; blank disables seeding, and a set value must
 *                  satisfy {@link com.example.demo.shared.inputs.UserPassword} or startup fails
 * @param firstName shown in the admin portal; defaults to {@code Admin}
 * @param lastName  optional
 */
@ConfigurationProperties("app.seed.admin")
public record AdminSeedProperties(String email, String password, String firstName, String lastName) {

    public AdminSeedProperties {
        firstName = firstName == null || firstName.isBlank() ? "Admin" : firstName;
    }

    /** Whether both credentials are present — the switch that turns seeding on. */
    public boolean configured() {
        return email != null && !email.isBlank() && password != null && !password.isBlank();
    }
}
