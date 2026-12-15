package com.example.demo.content.internal.domain.pages.partnerspage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The "who we work with" cards. Stable {@link #key()} is {@code "partnersAudiences"}; each card hides independently.
 *
 * <p>{@code iconKey} is a name the storefront draws ({@code tour}, {@code transfer}, {@code hotel}) — the same
 * arrangement every other iconised section uses. The page previously stored raw SVG path data in its card array,
 * which is not content an admin can meaningfully edit and would have been a way to put arbitrary drawing
 * instructions into a page.
 */
public record PartnersAudiences(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        List<Audience> audiences) implements Section {

    /** The stable section key for the audiences band. */
    public static final String KEY = "partnersAudiences";

    public PartnersAudiences {
        audiences = audiences == null ? List.of() : List.copyOf(audiences);
    }

    /** One kind of partner we sell for. */
    public record Audience(boolean visible, String iconKey, Translated<String> title, Translated<String> body) {
    }

    /** The built-in default audiences — shown, three cards, the copy the storefront shipped with. */
    public static PartnersAudiences defaults() {
        return new PartnersAudiences(
                KEY,
                true,
                Translations.englishOnly("Who we work with"),
                Translations.englishOnly("If you run it, we can sell it"),
                List.of(
                        audience("tour", "Excursion & tour operators",
                                "Day trips, diving, desert safaris, city tours, private guides. If you run it, we "
                                        + "can sell it."),
                        audience("transfer", "Transfer & fleet companies",
                                "Airport pickups, hotel shuttles, private drivers. Flight-tracked bookings, paid "
                                        + "per completed ride."),
                        audience("hotel", "Hotels & resorts",
                                "Offer your guests curated trips without running them yourself, and earn on every "
                                        + "booking.")));
    }

    private static Audience audience(String iconKey, String title, String body) {
        return new Audience(true, iconKey, Translations.englishOnly(title), Translations.englishOnly(body));
    }
}
