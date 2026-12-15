package com.example.demo.content.internal.domain.pages.partnerspage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The partners page <strong>hero</strong>. Stable {@link #key()} is {@code "partnersHero"}.
 *
 * <p>Both buttons are labels only: applying is a {@code mailto:} the page builds from the company address, and the
 * secondary jumps to the how-it-works band on the same page.
 */
public record PartnersHero(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        Translated<String> body, Translated<String> applyCtaLabel, Translated<String> howCtaLabel)
        implements Section {

    /** The stable section key for the partners hero. */
    public static final String KEY = "partnersHero";

    /** The built-in default partners hero — shown, carrying the copy the storefront shipped with. */
    public static PartnersHero defaults() {
        return new PartnersHero(
                KEY,
                true,
                Translations.englishOnly("Partner with us"),
                Translations.englishOnly("Fill your seats with travellers who book ahead"),
                Translations.englishOnly(
                        "No listing fee. You keep control of your availability and pricing. We bring the guests, "
                                + "handle the payment, and hand you a booking that is ready to run."),
                Translations.englishOnly("Apply to partner"),
                Translations.englishOnly("See how it works"));
    }
}
