package com.example.demo.content.internal.domain.pages.careerspage;

import com.example.demo.content.internal.domain.pages.Link;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The closing card of the careers page — the "apply anyway" nudge. Stable {@link #key()} is {@code "careersCta"}.
 *
 * <p>{@code applyCtaLabel} is only a label: the button is a {@code mailto:} the page builds from the company
 * address. {@code secondaryCta} is an ordinary link, so it carries its own target.
 */
public record CareersCta(String key, boolean visible, Translated<String> heading, Translated<String> body,
        Translated<String> applyCtaLabel, Link secondaryCta) implements Section {

    /** The stable section key for the careers closing card. */
    public static final String KEY = "careersCta";

    /** The built-in default closing card — shown, carrying the copy the storefront shipped with. */
    public static CareersCta defaults() {
        return new CareersCta(
                KEY,
                true,
                Translations.englishOnly("Not sure you tick every box?"),
                Translations.englishOnly(
                        "Apply anyway. We have hired people who met half the list and were exactly right — and we "
                                + "would rather read one honest paragraph than a CV shaped to match keywords."),
                Translations.englishOnly("Get in touch"),
                new Link(Translations.englishOnly("Read our story"), "/about", false));
    }
}
