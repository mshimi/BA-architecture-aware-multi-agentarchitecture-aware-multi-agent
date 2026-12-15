package com.example.demo.email.application;

import com.example.demo.email.domain.EmailMessage;
import com.example.demo.email.domain.template.EmailTemplateKind;
import com.example.demo.email.domain.template.TemplateCopy;
import com.example.demo.email.domain.template.PreviewSamples;
import com.example.demo.email.domain.template.defaults.EmailTemplateDefaults;
import com.example.demo.email.external.ContentGateway;
import com.example.demo.language.Language;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Composes the module's outbound messages from the {@link EmailTemplateKind} templates — the admin's wording
 * where they have saved one, the built-in default otherwise ({@link TemplateStore} decides, so nothing here
 * knows or cares which).
 *
 * <p>One method per mail rather than a generic {@code render(kind, model)}: the model is a
 * {@code Map<String,String>}, and a map is exactly the shape that lets a caller quietly forget a key. A named
 * method with typed parameters cannot. It is also where the model is BUILT — links from config, dates formatted
 * for the recipient's locale — so a template never has to compute anything.
 *
 * <p><strong>Everything is pre-formatted here.</strong> A template substitutes strings and nothing else: no
 * dates, no numbers, no conditionals. The pickup time is a Hurghada wall time and only this layer knows that;
 * a template that could format a date would eventually format that one wrong.
 *
 * <p><strong>The unresolved-placeholder guard is the point of the whole design.</strong> If saved copy
 * references a variable this method does not supply, the render is thrown away and the built-in default is used
 * instead. Verification and password reset are account-recovery paths: one bad edit must not be able to lock
 * every new customer out of the platform, and a mail reading "Hello {kundenName}" is worse than one in the
 * wrong wording.
 */
@Component
public class EmailMessages {

    private static final Logger log = LoggerFactory.getLogger(EmailMessages.class);

    /** Where the storefront's times are wall times — the pickup is "07:30 in Hurghada", not an instant. */
    private static final ZoneId LOCAL = com.example.demo.shared.domain.time.BusinessTime.ZONE;

    private final TemplateStore templates;
    private final HtmlLayout layout;
    private final ContentGateway content;
    private final String frontendUrl;
    private final String verifyPath;
    private final String resetPath;
    private final String emailChangePath;
    /** Absolute, publicly reachable API origin — the logo is served from it. Blank means text-only branding. */
    private final String apiUrl;

    public EmailMessages(TemplateStore templates, HtmlLayout layout, ContentGateway content,
            @Value("${app.frontend.url:}") String frontendUrl,
            @Value("${notification.email.verify-path:/verify-email}") String verifyPath,
            @Value("${notification.email.reset-path:/reset-password}") String resetPath,
            @Value("${notification.email.change-path:/change-email}") String emailChangePath,
            @Value("${app.api.url:}") String apiUrl) {
        this.templates = templates;
        this.layout = layout;
        this.content = content;
        this.frontendUrl = frontendUrl == null ? "" : frontendUrl.trim();
        this.verifyPath = verifyPath;
        this.resetPath = resetPath;
        this.emailChangePath = emailChangePath;
        this.apiUrl = apiUrl == null ? "" : apiUrl.trim();
    }

    /** The one-time verification link — the mail an email registration cannot complete without. */
    public EmailMessage verifyEmail(String to, Language language, String displayName, String rawToken,
            Instant expiresAt) {
        return render(EmailTemplateKind.VERIFY_EMAIL, to, language, Map.of(
                "displayName", greetingName(displayName, to),
                "verifyLink", link(verifyPath, rawToken),
                "validUntil", moment(expiresAt, language)));
    }

    /** The one-time password-reset link. */
    public EmailMessage resetPassword(String to, Language language, String displayName, String rawToken,
            Instant expiresAt) {
        return render(EmailTemplateKind.PASSWORD_RESET, to, language, Map.of(
                "displayName", greetingName(displayName, to),
                "resetLink", link(resetPath, rawToken),
                "validUntil", moment(expiresAt, language)));
    }

    /** The email-change confirmation — sent TO THE NEW address, which must prove itself for the move to land. */
    public EmailMessage emailChangeConfirm(String to, Language language, String displayName, String rawToken,
            Instant expiresAt) {
        return render(EmailTemplateKind.EMAIL_CHANGE_CONFIRM, to, language, Map.of(
                "displayName", greetingName(displayName, to),
                "confirmLink", link(emailChangePath, rawToken),
                "validUntil", moment(expiresAt, language)));
    }

    /** The linkless notice to the OLD address that someone asked to move the account. */
    public EmailMessage emailChangeNotice(String to, Language language, String displayName, String newEmail) {
        return render(EmailTemplateKind.EMAIL_CHANGE_NOTICE, to, language, Map.of(
                "displayName", greetingName(displayName, to),
                "newEmail", nullSafe(newEmail)));
    }

    /** A sign-in method was added — the did-you-do-this notice. {@code provider} stays a brand name. */
    public EmailMessage credentialLinked(String to, Language language, String displayName, String provider) {
        return render(EmailTemplateKind.CREDENTIAL_LINKED, to, language, Map.of(
                "displayName", greetingName(displayName, to),
                "provider", nullSafe(provider)));
    }

    /** A sign-in method was removed. Same courtesy, other direction. */
    public EmailMessage credentialUnlinked(String to, Language language, String displayName, String provider) {
        return render(EmailTemplateKind.CREDENTIAL_UNLINKED, to, language, Map.of(
                "displayName", greetingName(displayName, to),
                "provider", nullSafe(provider)));
    }

    /**
     * The paid order line became a booking — the confirmation with the {@code BKG-} reference the customer
     * tracks it under. One mail per booking; {@code orderReference} ties a multi-booking order's mails to
     * the one payment. The total is pre-formatted here (amount + currency code) — a template never touches
     * a number.
     */
    public EmailMessage bookingConfirmation(String to, Language language, String displayName,
            String bookingReference, String orderReference, com.example.demo.shared.domain.money.Money total) {
        return render(EmailTemplateKind.BOOKING_CONFIRMATION, to, language, Map.of(
                "displayName", greetingName(displayName, to),
                "reference", nullSafe(bookingReference),
                "orderReference", nullSafe(orderReference),
                "total", total == null ? "" : total.amount().toPlainString() + " " + total.currency().code()));
    }

    /** When and where the customer is collected — first announcement and every correction alike. */
    public EmailMessage pickupDetails(String to, Language language, String displayName, String bookingReference,
            LocalDateTime pickupAt, String pickupPoint, String locationDescription) {
        String where = locationDescription == null || locationDescription.isBlank()
                ? pickupPoint
                : pickupPoint + " (" + locationDescription + ")";
        return render(EmailTemplateKind.PICKUP_DETAILS, to, language, Map.of(
                "displayName", greetingName(displayName, to),
                "reference", nullSafe(bookingReference),
                "pickupPoint", nullSafe(where),
                "pickupAt", pickupAt == null ? "" : localizedDateTime(language).format(pickupAt)));
    }

    /** Where the group now forms — sent when ops moves a trip's meeting point. */
    public EmailMessage meetingPointChanged(String to, Language language, String displayName,
            String bookingReference, String meetingPoint, String address) {
        String where = address == null || address.isBlank()
                ? meetingPoint
                : meetingPoint + " (" + address + ")";
        return render(EmailTemplateKind.MEETING_POINT_CHANGED, to, language, Map.of(
                "displayName", greetingName(displayName, to),
                "reference", nullSafe(bookingReference),
                "meetingPoint", nullSafe(where)));
    }

    /**
     * The trip ran — the "how was it?" mail with the door straight to the review form. The link is
     * {@code /review/{reference}} on the storefront, which opens the review lazily: no token, nothing to
     * expire, it works whenever the customer gets around to it.
     */
    public EmailMessage reviewInvitation(String to, Language language, String displayName,
            String bookingReference) {
        String reviewLink = UriComponentsBuilder
                .fromUriString(frontendUrl.isBlank() ? "http://localhost:3000" : frontendUrl)
                .pathSegment("review", nullSafe(bookingReference))
                .build()
                .toUriString();
        return render(EmailTemplateKind.REVIEW_INVITATION, to, language, Map.of(
                "displayName", greetingName(displayName, to),
                "reference", nullSafe(bookingReference),
                "reviewLink", reviewLink));
    }

    /** The customer's copy of an admin's answer on a support ticket. */
    public EmailMessage supportReplied(String to, Language language, String displayName, String excerpt) {
        return render(EmailTemplateKind.SUPPORT_REPLY, to, language, Map.of(
                "displayName", greetingName(displayName, to),
                "excerpt", excerpt == null ? "" : excerpt.trim()));
    }

    /**
     * The staff alert. No language argument on purpose: it goes to one office inbox, which has no preference of
     * its own, so {@link EmailTemplateKind.Audience#STAFF} pins it to English at render time.
     */
    public EmailMessage newTicketAlert(String to, String subject, String category) {
        return render(EmailTemplateKind.SUPPORT_TICKET_ALERT, to, null, Map.of(
                "subject", nullSafe(subject),
                "category", nullSafe(category)));
    }

    /**
     * The stand-down notice to a supplier whose service was called off. No language argument — a company
     * inbox has no stored preference, so {@link EmailTemplateKind.Audience#SUPPLIER} pins it to English.
     *
     * <p>The settlement block is composed HERE, because it is conditional and a template cannot be: which
     * lines appear depends on which figures exist, and "you release 120.00 USD" must never print as
     * "you release " when nothing was held.
     */
    public EmailMessage supplierCancellation(String to, String companyName, String bookingReference,
            com.example.demo.shared.domain.money.Money supplierOwed,
            com.example.demo.shared.domain.money.Money supplierReleased) {
        return render(EmailTemplateKind.SUPPLIER_CANCELLATION, to, null, Map.of(
                "companyName", nullSafe(companyName),
                "reference", nullSafe(bookingReference),
                "settlement", settlementLines(supplierOwed, supplierReleased)));
    }

    // ── ON-REQUEST booking mails (docs/features/on-request-booking.md §6.5) ──────────────────────────────

    /** The customer submitted an on-request order — "we've asked the operator", with the answer deadline. */
    public EmailMessage bookingRequestReceived(String to, Language language, String displayName,
            String orderReference, String excursion, java.time.LocalDate date, Instant answerUntil) {
        return render(EmailTemplateKind.BOOKING_REQUEST_RECEIVED, to, language, Map.of(
                "displayName", greetingName(displayName, to),
                "reference", nullSafe(orderReference),
                "excursion", nullSafe(excursion),
                "date", day(date, language),
                "answerUntil", moment(answerUntil, language)));
    }

    /**
     * The operator said yes — "complete your payment" with the checkout deep link and the pay deadline. The
     * link re-enters the existing checkout page by order reference; the CONFIRMED status lands it on step 3.
     */
    public EmailMessage bookingRequestConfirmed(String to, Language language, String displayName,
            String orderReference, String excursion, java.time.LocalDate date, Instant payUntil) {
        String payLink = UriComponentsBuilder
                .fromUriString(frontendUrl.isBlank() ? "http://localhost:3000" : frontendUrl)
                .path("/checkout")
                .queryParam("order", nullSafe(orderReference))
                .build()
                .toUriString();
        return render(EmailTemplateKind.BOOKING_REQUEST_CONFIRMED, to, language, Map.of(
                "displayName", greetingName(displayName, to),
                "reference", nullSafe(orderReference),
                "excursion", nullSafe(excursion),
                "date", day(date, language),
                "payLink", payLink,
                "payUntil", moment(payUntil, language)));
    }

    /**
     * The operator said no — the apology; nothing was charged. The note is pre-composed (empty when none was
     * recorded) so the copy never renders a dangling "Reason:" label.
     */
    public EmailMessage bookingRequestDeclined(String to, Language language, String displayName,
            String orderReference, String excursion, java.time.LocalDate date, String note) {
        return render(EmailTemplateKind.BOOKING_REQUEST_DECLINED, to, language, Map.of(
                "displayName", greetingName(displayName, to),
                "reference", nullSafe(orderReference),
                "excursion", nullSafe(excursion),
                "date", day(date, language),
                "note", note == null || note.isBlank() ? "" : note.trim()));
    }

    /**
     * The request the supplier must answer — to the reservation inbox, English (SUPPLIER audience). The party
     * is pre-composed prose ("2 adults, 1 child (age 7)"): its plural rules stay out of the templates.
     */
    public EmailMessage supplierBookingRequest(String to, String companyName, String orderReference,
            String excursion, java.time.LocalDate date, String timeSlot, String party, Instant answerUntil) {
        return render(EmailTemplateKind.SUPPLIER_BOOKING_REQUEST, to, null, Map.of(
                "companyName", nullSafe(companyName),
                "reference", nullSafe(orderReference),
                "excursion", nullSafe(excursion),
                "date", day(date, null),
                "timeSlot", nullSafe(timeSlot),
                "party", nullSafe(party),
                "answerUntil", moment(answerUntil, null)));
    }

    /** The supplier accepted, the customer never paid — stand the capacity down. */
    public EmailMessage supplierRequestLapsed(String to, String companyName, String orderReference,
            String excursion, java.time.LocalDate date) {
        return render(EmailTemplateKind.SUPPLIER_REQUEST_LAPSED, to, null, Map.of(
                "companyName", nullSafe(companyName),
                "reference", nullSafe(orderReference),
                "excursion", nullSafe(excursion),
                "date", day(date, null)));
    }

    /** The customer withdrew the request before paying — no answer needed, release any capacity. */
    public EmailMessage supplierRequestWithdrawn(String to, String companyName, String orderReference,
            String excursion, java.time.LocalDate date) {
        return render(EmailTemplateKind.SUPPLIER_REQUEST_WITHDRAWN, to, null, Map.of(
                "companyName", nullSafe(companyName),
                "reference", nullSafe(orderReference),
                "excursion", nullSafe(excursion),
                "date", day(date, null)));
    }

    /** A date without a time, localized — the departure day the request is about. */
    private static String day(java.time.LocalDate date, Language language) {
        if (date == null) {
            return "";
        }
        return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(localeOf(language)).format(date);
    }

    /** The money outcome as prose lines, only the lines that carry a figure — empty when neither does. */
    private static String settlementLines(com.example.demo.shared.domain.money.Money owed,
            com.example.demo.shared.domain.money.Money released) {
        StringBuilder lines = new StringBuilder();
        if (owed != null && owed.isPositive()) {
            lines.append("Still payable to you despite the cancellation: ").append(figure(owed));
        }
        if (released != null && released.isPositive()) {
            if (!lines.isEmpty()) {
                lines.append('\n');
            }
            lines.append("Released by this cancellation: ").append(figure(released));
        }
        if (lines.isEmpty()) {
            lines.append("Nothing remains payable on this booking.");
        }
        return lines.toString();
    }

    private static String figure(com.example.demo.shared.domain.money.Money money) {
        return money.amount().toPlainString() + " " + money.currency().code();
    }

    /**
     * Render {@code copy} against sample values — the admin's own draft, before it is saved.
     *
     * <p>Deliberately NOT routed through the fallback: a preview exists to show what the copy in front of you
     * does, including when it is wrong. Silently previewing the built-in instead would hide the very mistake the
     * admin opened the preview to catch.
     */
    public EmailMessage preview(EmailTemplateKind kind, Language language, TemplateCopy copy, String to) {
        Language target = kind.audience() != EmailTemplateKind.Audience.CUSTOMER || language == null
                ? Language.ENGLISH
                : language;
        Map<String, String> model = PreviewSamples.forKind(kind);
        String subject = TemplateCopy.fill(copy.subjectIn(target), model).strip();
        String body = TemplateCopy.fill(copy.bodyIn(target), model);
        String html = layout.render(body, subject, content.brand(target), logoUrl());
        return new EmailMessage(to == null || to.isBlank() ? "preview@example.com" : to, subject, body, html);
    }

    // ── rendering ────────────────────────────────────────────────────────────────────────────────────────

    private EmailMessage render(EmailTemplateKind kind, String to, Language language, Map<String, String> model) {
        // Only a CUSTOMER mail has a language to honour — staff and supplier inboxes render in English.
        Language target = kind.audience() != EmailTemplateKind.Audience.CUSTOMER || language == null
                ? Language.ENGLISH
                : language;

        TemplateCopy inForce = templates.inForce(kind);
        EmailMessage message = fill(inForce, kind, to, target, model);
        if (message != null) {
            return message;
        }

        // The saved copy references something we do not supply. Fall back rather than send braces to a person.
        log.error("Email template {} references unknown placeholders {} — falling back to the built-in copy",
                kind, unresolved(inForce, kind));
        EmailMessage fallback = fill(EmailTemplateDefaults.forKind(kind), kind, to, target, model);
        if (fallback == null) {
            // Only reachable if a DEFAULT is broken, which a test asserts cannot happen.
            throw new IllegalStateException("Built-in copy for " + kind + " has unresolvable placeholders");
        }
        return fallback;
    }

    /** The rendered message, or null when any placeholder was left unresolved. */
    private EmailMessage fill(TemplateCopy copy, EmailTemplateKind kind, String to, Language language,
            Map<String, String> model) {
        String subject = TemplateCopy.fill(copy.subjectIn(language), model);
        String body = TemplateCopy.fill(copy.bodyIn(language), model);
        boolean complete = kind.variables().containsAll(copy.placeholdersUsed());
        if (!complete) {
            return null;
        }
        // The HTML part is derived from the SAME rendered text, so the two can never say different things.
        String html = layout.render(body, subject.strip(), content.brand(language), logoUrl());
        return new EmailMessage(to, subject.strip(), body, html);
    }

    private static java.util.Set<String> unresolved(TemplateCopy copy, EmailTemplateKind kind) {
        java.util.Set<String> used = new java.util.LinkedHashSet<>(copy.placeholdersUsed());
        used.removeAll(kind.variables());
        return used;
    }

    // ── the model's values, formatted once, here ─────────────────────────────────────────────────────────

    /** The logo as an absolute URL, or null when no public API origin is configured (then the wordmark is text). */
    private String logoUrl() {
        if (apiUrl.isBlank()) {
            return null;
        }
        return content.brand(null).logoMediaId().map(id -> apiUrl + "/api/media/" + id).orElse(null);
    }

    private String link(String path, String rawToken) {
        return UriComponentsBuilder.fromUriString(frontendUrl.isBlank() ? "http://localhost:3000" : frontendUrl)
                .path(path)
                .queryParam("token", rawToken)
                .build()
                .toUriString();
    }

    /**
     * An absolute moment rather than "in 24 hours". A duration reads better in English and needs plural rules
     * in twelve languages — Russian alone has three forms — whereas the JDK localises an instant for free, and
     * "valid until 17:30 on 7 August" is the more precise thing to tell somebody anyway.
     */
    private static String moment(Instant instant, Language language) {
        if (instant == null) {
            return "";
        }
        return localizedDateTime(language).format(LocalDateTime.ofInstant(instant, LOCAL));
    }

    private static DateTimeFormatter localizedDateTime(Language language) {
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(localeOf(language));
    }

    private static Locale localeOf(Language language) {
        return language == null ? Locale.ENGLISH : Locale.forLanguageTag(language.locale());
    }

    /**
     * A name the greeting can use. Falling back to the address's local part rather than to a word like
     * "there": the greeting line is translated but this value is not, so any English filler would land
     * mid-sentence in a German or Russian mail.
     */
    private static String greetingName(String displayName, String to) {
        if (displayName != null && !displayName.isBlank()) {
            return displayName.trim();
        }
        int at = to == null ? -1 : to.indexOf('@');
        return at > 0 ? to.substring(0, at) : "";
    }

    private static String nullSafe(String value) {
        return value == null ? "" : value;
    }
}
