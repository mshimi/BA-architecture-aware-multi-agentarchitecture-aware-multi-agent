package com.example.demo.content.internal.domain.pages.partnerspage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The onboarding walk-through — first hello to first booking. Stable {@link #key()} is {@code "partnersSteps"};
 * steps are numbered by position, so reordering renumbers them.
 */
public record PartnersSteps(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        List<Step> steps) implements Section {

    /** The stable section key for the onboarding steps. */
    public static final String KEY = "partnersSteps";

    public PartnersSteps {
        steps = steps == null ? List.of() : List.copyOf(steps);
    }

    /** One onboarding step. */
    public record Step(boolean visible, Translated<String> title, Translated<String> body) {
    }

    /** The built-in default steps — shown, four steps, the copy the storefront shipped with. */
    public static PartnersSteps defaults() {
        return new PartnersSteps(
                KEY,
                true,
                Translations.englishOnly("How it works"),
                Translations.englishOnly("From first hello to first booking"),
                List.of(
                        step("Tell us about you",
                                "A short form: what you run, where, and how many guests you take. Five minutes."),
                        step("We check the essentials",
                                "Licences, insurance and safety, plus a call to understand how you operate. "
                                        + "Usually within a week."),
                        step("Build your listings together",
                                "We help write and photograph them properly — good listings sell, and we want "
                                        + "yours to."),
                        step("Go live and get booked",
                                "You appear in search the day we publish. First bookings usually land in the same "
                                        + "week.")));
    }

    private static Step step(String title, String body) {
        return new Step(true, Translations.englishOnly(title), Translations.englishOnly(body));
    }
}
