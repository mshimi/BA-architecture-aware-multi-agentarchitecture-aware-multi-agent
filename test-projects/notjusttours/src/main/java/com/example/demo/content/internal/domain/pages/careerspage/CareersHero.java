package com.example.demo.content.internal.domain.pages.careerspage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The careers page <strong>hero</strong>. Stable {@link #key()} is {@code "careersHero"}.
 *
 * <p>Two labels for the primary button, not one: it jumps to the roles list when there are openings and to the
 * hiring process when there are none, and those want different words. {@code rolesCtaLabel} may contain
 * {@code {count}}, which the storefront replaces with the number of open roles.
 *
 * <p>The speculative-application button is a {@code mailto:} the page builds from the company address — no email
 * address is stored here, for the same reason the contact cards store none.
 */
public record CareersHero(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        Translated<String> body, Translated<String> rolesCtaLabel, Translated<String> noRolesCtaLabel,
        Translated<String> speculativeCtaLabel) implements Section {

    /** The stable section key for the careers hero. */
    public static final String KEY = "careersHero";

    /** The built-in default careers hero — shown, carrying the copy the storefront shipped with. */
    public static CareersHero defaults() {
        return new CareersHero(
                KEY,
                true,
                Translations.of("Careers", "Karriere", "Вакансии", "Lavora con noi", "Werken bij ons", "Kariera",
                        "Кар'єра", "Empleo", "Kariéra", "Cariere", "Karrier", "Carrières"),
                Translations.englishOnly("Build the days people remember"),
                Translations.englishOnly(
                        // Was "a small team selling experiences in destinations around the world" — the business is one
                        // person, selling on the Red Sea. The second sentence was the true half and stays.
                        "We are a very small operation selling experiences on the Red Sea, and we expect to "
                                + "grow. The work is concrete: someone is standing at arrivals, and what we "
                                + "build decides how that goes."),
                Translations.englishOnly("See {count} open roles"),
                Translations.englishOnly("How we hire"),
                Translations.englishOnly("Send a speculative application"));
    }
}
