package com.example.demo.email.domain.template.defaults;

import com.example.demo.email.domain.template.EmailTemplateKind;
import com.example.demo.email.domain.template.TemplateCopy;
import java.util.EnumMap;
import java.util.Map;

/**
 * The built-in copy every mail ships with — the {@code email} counterpart of {@code content}'s
 * {@code PageDefaults}, and the reason this feature needs no seeding.
 *
 * <p><strong>Nothing is written to the database at startup.</strong> A mail renders from its default until an
 * admin saves an override, exactly as a storefront page does; a fresh database sends correct email in twelve
 * languages with zero rows in {@code email_templates}. Seeding would only create rows nobody edited, and then
 * the interesting question — "is this the wording we shipped, or the wording someone changed?" — could no
 * longer be answered by looking.
 *
 * <p><strong>It is also the safety net.</strong> Rendering falls back here when a row is missing, when the
 * saved copy has an unresolvable placeholder, or when a language was never filled in. Verification and
 * password reset are account-recovery paths: a bad edit must not be able to lock everyone out of the platform.
 *
 * <p>Every {@link EmailTemplateKind} has an entry — asserted by a test rather than left to discipline, because
 * a kind added without copy would fail at send time, in production, on the one mail that matters most.
 */
public final class EmailTemplateDefaults {

    private static final Map<EmailTemplateKind, TemplateCopy> COPY = new EnumMap<>(Map.ofEntries(
            Map.entry(EmailTemplateKind.VERIFY_EMAIL, VerifyEmailDefault.copy()),
            Map.entry(EmailTemplateKind.PASSWORD_RESET, PasswordResetDefault.copy()),
            Map.entry(EmailTemplateKind.EMAIL_CHANGE_CONFIRM, EmailChangeConfirmDefault.copy()),
            Map.entry(EmailTemplateKind.EMAIL_CHANGE_NOTICE, EmailChangeNoticeDefault.copy()),
            Map.entry(EmailTemplateKind.CREDENTIAL_LINKED, CredentialLinkedDefault.copy()),
            Map.entry(EmailTemplateKind.CREDENTIAL_UNLINKED, CredentialUnlinkedDefault.copy()),
            Map.entry(EmailTemplateKind.BOOKING_CONFIRMATION, BookingConfirmationDefault.copy()),
            Map.entry(EmailTemplateKind.PICKUP_DETAILS, PickupDetailsDefault.copy()),
            Map.entry(EmailTemplateKind.MEETING_POINT_CHANGED, MeetingPointChangedDefault.copy()),
            Map.entry(EmailTemplateKind.REVIEW_INVITATION, ReviewInvitationDefault.copy()),
            Map.entry(EmailTemplateKind.SUPPORT_REPLY, SupportReplyDefault.copy()),
            Map.entry(EmailTemplateKind.SUPPORT_TICKET_ALERT, SupportTicketAlertDefault.copy()),
            Map.entry(EmailTemplateKind.SUPPLIER_CANCELLATION, SupplierCancellationDefault.copy()),
            Map.entry(EmailTemplateKind.BOOKING_REQUEST_RECEIVED, BookingRequestReceivedDefault.copy()),
            Map.entry(EmailTemplateKind.BOOKING_REQUEST_CONFIRMED, BookingRequestConfirmedDefault.copy()),
            Map.entry(EmailTemplateKind.BOOKING_REQUEST_DECLINED, BookingRequestDeclinedDefault.copy()),
            Map.entry(EmailTemplateKind.SUPPLIER_BOOKING_REQUEST, SupplierBookingRequestDefault.copy()),
            Map.entry(EmailTemplateKind.SUPPLIER_REQUEST_LAPSED, SupplierRequestLapsedDefault.copy()),
            Map.entry(EmailTemplateKind.SUPPLIER_REQUEST_WITHDRAWN, SupplierRequestWithdrawnDefault.copy())));

    private EmailTemplateDefaults() {
    }

    /** The built-in copy for {@code kind} — never null; every kind ships one. */
    public static TemplateCopy forKind(EmailTemplateKind kind) {
        TemplateCopy copy = COPY.get(kind);
        if (copy == null) {
            throw new IllegalStateException("No built-in copy for " + kind + " — every kind must ship one");
        }
        return copy;
    }
}
