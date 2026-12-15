package com.example.demo.content.internal.domain.pages.careerspage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The hiring process. Stable {@link #key()} is {@code "careersHiring"}; steps are numbered by position, so adding or
 * reordering one renumbers the rest rather than leaving a stored number to drift out of step.
 */
public record CareersHiring(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        Translated<String> subheading, List<Step> steps) implements Section {

    /** The stable section key for the hiring process. */
    public static final String KEY = "careersHiring";

    public CareersHiring {
        steps = steps == null ? List.of() : List.copyOf(steps);
    }

    /** One step of the process. */
    public record Step(boolean visible, Translated<String> title, Translated<String> body) {
    }

    /** The built-in default hiring process — shown, four steps, the copy the storefront shipped with. */
    public static CareersHiring defaults() {
        return new CareersHiring(
                KEY,
                true,
                Translations.englishOnly("How we hire"),
                Translations.englishOnly("Four steps, about two weeks"),
                Translations.englishOnly(
                        "You will always know where you stand, and you will always hear back — including if it is a no."),
                List.of(
                        step("Apply",
                                "A CV and a few lines on why this role. No cover-letter theatre, no form with "
                                        + "twenty fields."),
                        step("Intro call",
                                "30 minutes with the hiring manager, both ways. Ask us anything — including the "
                                        + "awkward things."),
                        step("A real problem",
                                "A paid exercise or a working session on something we actually face. Never spec "
                                        + "work we would ship for free."),
                        step("Meet the team",
                                "Two conversations with people you would work beside daily, then a decision within "
                                        + "a week.")));
    }

    private static Step step(String title, String body) {
        return new Step(true, Translations.englishOnly(title), Translations.englishOnly(body));
    }
}
