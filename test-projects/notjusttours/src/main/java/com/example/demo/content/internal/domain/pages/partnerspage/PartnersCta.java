package com.example.demo.content.internal.domain.pages.partnerspage;

import com.example.demo.content.internal.domain.pages.Link;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The closing "ready to talk?" card beside the requirements. Stable {@link #key()} is {@code "partnersCta"}.
 *
 * <p>{@code applyCtaLabel} is a label only — the button is a {@code mailto:} the page builds from the company
 * address. {@code supplierNote} is the restricted markdown line pointing an existing partner at the supplier portal.
 */
public record PartnersCta(String key, boolean visible, Translated<String> heading, Translated<String> body,
        Translated<String> applyCtaLabel, Link secondaryCta, Translated<String> supplierNote) implements Section {

    /** The stable section key for the partners closing card. */
    public static final String KEY = "partnersCta";

    /** The built-in default closing card — shown, carrying the copy the storefront shipped with. */
    public static PartnersCta defaults() {
        return new PartnersCta(
                KEY,
                true,
                Translations.englishOnly("Ready to talk?"),
                Translations.englishOnly(
                        "Send us what you run and where. We read every application ourselves and reply within a few "
                                + "days — no automated rejection, no silence."),
                Translations.englishOnly("Apply to partner"),
                new Link(Translations.englishOnly("Ask a question first"), "/contact", false),
                Translations.englishOnly("Already a partner? Sign in to the [supplier portal](/supplier)."));
    }
}
