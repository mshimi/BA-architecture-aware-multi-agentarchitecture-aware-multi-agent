package com.example.demo.content.internal.domain.pages.companypage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * How to reach the company — the addresses and numbers the contact page, the footer and the legal pages all print.
 *
 * <p>Three separate mailboxes because they route to different people and appear in different places: {@code email}
 * is the general one, {@code supportEmail} goes to the team handling live bookings, and {@code privacyEmail} is the
 * one a data-protection request must go to (it is named in the privacy policy, so it has to be a real, monitored
 * inbox).
 *
 * <p>Everything here except {@code openingHours} is a machine-readable identifier — an address, a dialling number —
 * that is the same in every language, so it stays a plain {@link String}. {@code phone} is stored the way it should
 * be <em>displayed</em>; the frontend derives the {@code tel:} link from it. {@code whatsappNumber} is digits only
 * (no {@code +}, no spaces), which is what a {@code wa.me} link needs.
 */
public record CompanyContact(String key, boolean visible, String email, String supportEmail, String privacyEmail,
        String phone, String whatsappNumber, Translated<String> openingHours) implements Section {

    /** The stable section key for the contact block. */
    public static final String KEY = "contact";

    /** The built-in default — placeholders matching what the storefront shipped with. */
    /**
     * The real contact details.
     *
     * <p><strong>One mailbox, named three times.</strong> This block used to ship {@code hello@}, {@code support@}
     * and {@code privacy@}, and none of them existed — the only working address is {@code info@}. That was not a
     * cosmetic problem: {@code supportEmail} reaches {@code CompanyProfile}, which prints it in the footer of every
     * email the platform sends and on every voucher PDF under "Need help?", so a customer holding a travel document
     * was given a dead address beside a placeholder phone number. {@code privacyEmail} is worse in kind — a
     * data-protection contact that bounces does not satisfy Art. 13/14 GDPR.
     *
     * <p>All three therefore point at {@code info@} until separate mailboxes actually exist. The send path was
     * already correct ({@code MAIL_FROM} and {@code SUPPORT_INBOX} are {@code info@}); only the displayed addresses
     * were wrong.
     *
     * <p>The phone and WhatsApp number replace {@code +49 2323 000000} / {@code 00000000000}. The same number is
     * also the 24/7 emergency line for guests already travelling — see {@code ContactHours}.
     */
    public static CompanyContact defaults() {
        return new CompanyContact(
                KEY,
                true,
                "info@notjusttours.com",
                "info@notjusttours.com",
                "info@notjusttours.com",
                "+49 176 41679666",
                "4917641679666",
                Translations.of("Every day, 08:00 – 22:00 (CET)",
                        "Täglich, 08:00 – 22:00 Uhr (MEZ)",
                        "Ежедневно, 08:00 – 22:00 (CET)",
                        "Tutti i giorni, 08:00 – 22:00 (CET)",
                        "Elke dag, 08:00 – 22:00 (CET)",
                        "Codziennie, 08:00 – 22:00 (CET)",
                        "Щодня, 08:00 – 22:00 (CET)",
                        "Todos los días, 08:00 – 22:00 (CET)",
                        "Denně, 08:00 – 22:00 (SEČ)",
                        "În fiecare zi, 08:00 – 22:00 (CET)",
                        "Minden nap, 08:00 – 22:00 (CET)",
                        "Tous les jours, 08:00 – 22:00 (CET)"));
    }
}
