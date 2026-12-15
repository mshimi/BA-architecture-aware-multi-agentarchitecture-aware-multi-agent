package com.example.demo.content.internal.domain.pages.layoutpage;

import com.example.demo.content.internal.domain.pages.Section;
import java.util.List;

/**
 * The payment methods shown in the footer's commerce row. Stable {@link #key()} is {@code "siteFooter"}.
 *
 * <p>Almost nothing is left of what this section used to hold, and each departure had a reason.
 *
 * <p>Its <strong>wording</strong> — the tagline, the column headings, every link label, the copyright and the small
 * print — moved to the storefront's translation catalogues. The footer is chrome on every page, and chrome has to
 * switch language on the spot: a client component reading a catalogue re-renders the instant the language changes,
 * while anything the server resolved from a {@code Translated} waits for the page to be re-rendered. With its labels
 * stored here the footer visibly lagged the rest of the page on every switch.
 *
 * <p>Its <strong>social profiles</strong> moved to {@code CompanySocials} on the company page, next to the WhatsApp
 * number and the logos. A profile is part of how the company is reachable, not a property of the component that
 * happens to render it — and anything else that wants to link one now reads the same list.
 *
 * <p>What remains is a list of brand names for the methods the shop accepts: not translatable, not company identity,
 * and changing whenever the payment setup does.
 */
public record SiteFooter(String key, boolean visible, List<String> paymentBadges) implements Section {

    /** The stable section key for the footer's payment row. */
    public static final String KEY = "siteFooter";

    public SiteFooter {
        paymentBadges = paymentBadges == null ? List.of() : List.copyOf(paymentBadges);
    }

    /** The built-in default — the methods the storefront shipped with. */
    public static SiteFooter defaults() {
        return new SiteFooter(KEY, true, List.of("VISA", "Mastercard", "Amex", "PayPal", "Apple Pay"));
    }
}
