package com.example.demo.admin;

import java.util.EnumSet;
import java.util.Set;

/**
 * The permissions an administrator can be granted — the developer-defined, closed set of things the back office
 * lets one admin do and another not. Public API of the {@code admin} module: the codes are what the security
 * layer mints into an admin's token ({@code PERM_<code>}) and what a path rule demands; the labels and
 * descriptions are what the console shows, so it never invents its own wording for a code.
 *
 * <p>Granting is the admin module's business, enforcing is the security layer's — today only
 * {@link #MANAGE_ADMINS} is enforced (on the admin-management endpoints); the rest are grantable and shown, and
 * each area's own rule opens the day that area is gated. Admins cannot create or delete codes.
 */
public enum AdminPermission {

    MANAGE_ADMINS("Manage admins",
            "Invite, promote and revoke administrators, and edit what each of them may do."),
    VALIDATE_SUPPLIERS("Validate suppliers",
            "Approve or reject supplier applications and change a supplier's standing."),
    MANAGE_SUPPLIER_PERMISSIONS("Manage supplier permissions",
            "Decide what a supplier's own users may do on the partner portal."),
    MANAGE_EXCHANGE_RATES("Manage exchange rates",
            "Set and refresh the rates the storefront converts prices with."),
    MANAGE_CURRENCIES("Manage currencies",
            "Enable, disable and configure the currencies the platform sells in."),
    MANAGE_LANGUAGES("Manage languages",
            "Enable, disable and configure the languages the storefront speaks."),
    MANAGE_TRANSLATIONS("Manage translations",
            "Edit the platform's translated texts and templates."),
    MANAGE_CONTENT("Manage content",
            "Edit the storefront's pages, FAQ and email templates."),
    MANAGE_CATALOG("Manage catalog",
            "Publish, price and edit excursions and transfers on behalf of suppliers."),
    MANAGE_PAYOUTS("Manage payouts",
            "Record and release supplier and processor payouts — money leaves on this say-so."),
    MANAGE_CREDITS("Manage credits",
            "Grant goodwill credit, pay a credit out, and block or unblock a customer's balance."),
    VIEW_AUDIT_LOG("View audit log",
            "Read the trail of privileged actions taken across the platform."),
    DELETE_GYG_AUDIT("Clear GetYourGuide request history",
            "Permanently clear GYG request records within an explicitly selected environment and date range."),
    VIEW_REGISTRATION_SECURITY("View registration security",
            "Inspect registration attempts and related security signals."),
    MANAGE_REGISTRATION_SECURITY("Manage registration security",
            "Start and stop temporary detailed registration capture."),
    DELETE_UNVERIFIED_CUSTOMERS("Delete unverified customers",
            "Find and permanently remove unused customer accounts awaiting email verification.");

    private final String label;
    private final String description;

    AdminPermission(String label, String description) {
        this.label = label;
        this.description = description;
    }

    /** The wire / authority code — the enum name; the token carries it as {@code PERM_<code>}. */
    public String code() {
        return name();
    }

    /** A short human name for the console. */
    public String label() {
        return label;
    }

    /** One line saying what holding it lets an admin do. */
    public String description() {
        return description;
    }

    /** Every permission there is — what a bootstrap or backfilled administrator is granted. */
    public static Set<AdminPermission> all() {
        return EnumSet.allOf(AdminPermission.class);
    }
}
