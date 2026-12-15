package com.example.demo.content.internal.domain.pages.partnerspage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The "why partner with us" grid — the commercial promises. Stable {@link #key()} is {@code "partnersBenefits"};
 * each benefit hides independently.
 *
 * <p>Worth an admin's attention rather than a developer's: these are commitments about fees, payout cycles and
 * oversell policy, and when one of those changes the page has to change with it the same day.
 */
public record PartnersBenefits(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        Translated<String> subheading, List<Benefit> benefits) implements Section {

    /** The stable section key for the benefits grid. */
    public static final String KEY = "partnersBenefits";

    public PartnersBenefits {
        benefits = benefits == null ? List.of() : List.copyOf(benefits);
    }

    /** One promise made to a partner. */
    public record Benefit(boolean visible, Translated<String> title, Translated<String> body) {
    }

    /** The built-in default benefits — shown, six entries, the copy the storefront shipped with. */
    public static PartnersBenefits defaults() {
        return new PartnersBenefits(
                KEY,
                true,
                Translations.englishOnly("Why partner with us"),
                Translations.englishOnly("Built to be worth your while"),
                Translations.englishOnly(
                        "We only make money when you do, which keeps our incentives pointed the same way as yours."),
                List.of(
                        benefit("No listing fee, ever",
                                "You pay nothing to be on the platform. We earn a commission only when a booking "
                                        + "completes — if we don't sell, you don't pay."),
                        benefit("You own your availability",
                                "Set your own capacity, blackout dates and cut-off times. We never oversell you, "
                                        + "and we never book a seat you haven't opened."),
                        benefit("Paid on a schedule you can plan around",
                                "Completed bookings are settled on a fixed cycle with a statement you can reconcile "
                                        + "line by line. No chasing, no surprises."),
                        benefit("Travellers who arrive prepared",
                                "Every booking carries passenger counts, pickup details and any dietary or "
                                        + "accessibility need up front — so your day starts organised."),
                        benefit("Your own supplier dashboard",
                                "See tomorrow's manifest, confirm or decline, upload photos, and update prices "
                                        + "yourself. No emails, no spreadsheets."),
                        benefit("Reach beyond your own channel",
                                "We sell in twelve languages and multiple currencies. Guests who would never find "
                                        + "your website find you here.")));
    }

    private static Benefit benefit(String title, String body) {
        return new Benefit(true, Translations.englishOnly(title), Translations.englishOnly(body));
    }
}
