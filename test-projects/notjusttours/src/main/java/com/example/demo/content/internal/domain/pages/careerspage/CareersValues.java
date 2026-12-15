package com.example.demo.content.internal.domain.pages.careerspage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The "how we work" band — the handful of values a new joiner would actually notice. Stable {@link #key()} is
 * {@code "careersValues"}; each value hides independently and is numbered by its position, so reordering renumbers.
 */
public record CareersValues(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        Translated<String> subheading, List<Value> values) implements Section {

    /** The stable section key for the careers values band. */
    public static final String KEY = "careersValues";

    public CareersValues {
        values = values == null ? List.of() : List.copyOf(values);
    }

    /** One value — a title over a short paragraph. */
    public record Value(boolean visible, Translated<String> title, Translated<String> body) {
    }

    /** The built-in default values band — shown, four values, the copy the storefront shipped with. */
    public static CareersValues defaults() {
        return new CareersValues(
                KEY,
                true,
                Translations.englishOnly("How we work"),
                Translations.englishOnly("Four things we actually mean"),
                Translations.englishOnly(
                        "Every company lists values. These are the ones you would notice in your first week."),
                List.of(
                        value("The guest is a person, not a booking",
                                "Every decision gets weighed against one question: would this be good for the "
                                        + "traveller standing at arrivals at 2am? If not, we don't ship it."),
                        value("Small team, real ownership",
                                "You will own something end to end and see it go live within days. Nobody here is a "
                                        + "ticket-taker waiting for a spec."),
                        value("Say the hard thing early",
                                "Bad news travels fast and blamelessly. We would rather rework a plan on Tuesday "
                                        + "than discover it broke on Friday."),
                        value("Write it down",
                                "We are spread across time zones, so decisions live in writing, not in someone's "
                                        + "head. It makes us slower to speak and faster to move.")));
    }

    private static Value value(String title, String body) {
        return new Value(true, Translations.englishOnly(title), Translations.englishOnly(body));
    }
}
