package com.example.demo.email.domain.template;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Every mail this platform sends — and, for each, exactly which placeholders its copy may reference.
 *
 * <p><strong>The enum IS the primary key.</strong> One row per constant in {@code email_templates}: no surrogate
 * id, because there is nothing to identify beyond "which mail is this". The set is therefore closed and defined
 * in code — an admin edits the wording of a mail, but cannot invent a mail nobody sends. A template with no
 * listener behind it would be copy that never reaches anyone.
 *
 * <p><strong>The variable list is a contract, not documentation.</strong> It is what the admin editor lists as
 * available, what the save validation checks the copy against (a typo'd {@code {userName}} would otherwise reach
 * a customer's inbox as literal braces), and what a test asserts each listener actually supplies. Adding a
 * variable means adding it here first; nothing else can silently drift from it.
 *
 * <p><strong>Audience decides the language.</strong> A {@link Audience#CUSTOMER} mail renders in the recipient's
 * own language; a {@link Audience#STAFF} mail goes to the office inbox and renders in English, because the
 * office is one inbox with no preference of its own.
 */
public enum EmailTemplateKind {

    /** The one-time link that activates an account. Without it an email registration can never complete. */
    VERIFY_EMAIL(Audience.CUSTOMER, "displayName", "verifyLink", "validUntil"),

    /** The one-time link that sets a new password. */
    PASSWORD_RESET(Audience.CUSTOMER, "displayName", "resetLink", "validUntil"),

    /** The paid order became a booking — the confirmation with the reference the customer tracks it under. */
    BOOKING_CONFIRMATION(Audience.CUSTOMER, "displayName", "reference", "orderReference", "total"),

    /** When the customer is collected, and from where — sent on every announcement and every correction. */
    PICKUP_DETAILS(Audience.CUSTOMER, "displayName", "reference", "pickupPoint", "pickupAt"),

    /** The group's forming place moved — where to go now. Only trips without a pickup ever get this. */
    MEETING_POINT_CHANGED(Audience.CUSTOMER, "displayName", "reference", "meetingPoint"),

    /** The trip ran — the warm "how was it?" mail with the link straight to the review form. */
    REVIEW_INVITATION(Audience.CUSTOMER, "displayName", "reference", "reviewLink"),

    /** An admin answered a support ticket; the customer gets the reply in their inbox. */
    SUPPORT_REPLY(Audience.CUSTOMER, "displayName", "excerpt"),

    /** A customer opened a ticket — the alert to the staff inbox, not to a person. */
    SUPPORT_TICKET_ALERT(Audience.STAFF, "subject", "category"),

    /**
     * A service the company already held was called off — the stand-down notice to the supplier's
     * reservation inbox, with the settlement as it now stands.
     */
    SUPPLIER_CANCELLATION(Audience.SUPPLIER, "companyName", "reference", "settlement"),

    // ── ON-REQUEST booking (docs/features/on-request-booking.md §6.5) ────────────────────────────────────

    /** The customer submitted an on-request order — "we've asked the operator; answer by {answerUntil}". */
    BOOKING_REQUEST_RECEIVED(Audience.CUSTOMER, "displayName", "reference", "excursion", "date", "answerUntil"),

    /** The supplier said yes — "confirmed! complete your payment" with the deep link and the pay deadline. */
    BOOKING_REQUEST_CONFIRMED(Audience.CUSTOMER, "displayName", "reference", "excursion", "date", "payLink",
            "payUntil"),

    /** The supplier said no — the apology; nothing was charged. {@code note} carries their reason, if any. */
    BOOKING_REQUEST_DECLINED(Audience.CUSTOMER, "displayName", "reference", "excursion", "date", "note"),

    /** A booking request for the supplier to confirm — sent to the company's reservation inbox on submit. */
    SUPPLIER_BOOKING_REQUEST(Audience.SUPPLIER, "companyName", "reference", "excursion", "date", "timeSlot",
            "party", "answerUntil"),

    /** The supplier had accepted but the customer never paid — stand the capacity down. */
    SUPPLIER_REQUEST_LAPSED(Audience.SUPPLIER, "companyName", "reference", "excursion", "date"),

    /** The customer withdrew their request before paying — no answer needed, release any capacity. */
    SUPPLIER_REQUEST_WITHDRAWN(Audience.SUPPLIER, "companyName", "reference", "excursion", "date"),

    /** The one-time link that lands an email change — sent TO THE NEW address, which must prove itself. */
    EMAIL_CHANGE_CONFIRM(Audience.CUSTOMER, "displayName", "confirmLink", "validUntil"),

    /**
     * The plain notice to the OLD address that someone asked to move the account — no token, no link to
     * click: the courtesy that makes a hijack attempt visible while it can still be stopped.
     */
    EMAIL_CHANGE_NOTICE(Audience.CUSTOMER, "displayName", "newEmail"),

    /** A sign-in method was added to the account — the did-you-do-this notice, linkless like its siblings. */
    CREDENTIAL_LINKED(Audience.CUSTOMER, "displayName", "provider"),

    /** A sign-in method was removed. Same courtesy, other direction. */
    CREDENTIAL_UNLINKED(Audience.CUSTOMER, "displayName", "provider");

    /**
     * Who reads it, which is what decides the language it renders in. Only a {@link #CUSTOMER} has a stored
     * preference; staff and supplier inboxes belong to organisations and render in English.
     */
    public enum Audience { CUSTOMER, STAFF, SUPPLIER }

    private final Audience audience;
    private final Set<String> variables;

    EmailTemplateKind(Audience audience, String... variables) {
        this.audience = audience;
        this.variables = Set.copyOf(new LinkedHashSet<>(List.of(variables)));
    }

    public Audience audience() {
        return audience;
    }

    /** The placeholder names this template's copy may use, without braces. */
    public Set<String> variables() {
        return variables;
    }

    /** Whether {@code name} is a placeholder this template is allowed to reference. */
    public boolean allows(String name) {
        return variables.contains(name);
    }
}
