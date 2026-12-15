package com.example.demo.content.internal.domain.pages.partnerspage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * What a partner has to bring — the licence, insurance and responsiveness bar. Stable {@link #key()} is
 * {@code "partnersRequirements"}.
 *
 * <p>Editable for a practical reason rather than a cosmetic one: this list is the public statement of what the
 * company checks before it sells someone's trips, and it has to be able to change the day the actual policy does.
 */
public record PartnersRequirements(String key, boolean visible, Translated<String> heading, Translated<String> body,
        List<Translated<String>> requirements) implements Section {

    /** The stable section key for the requirements card. */
    public static final String KEY = "partnersRequirements";

    public PartnersRequirements {
        requirements = requirements == null ? List.of() : List.copyOf(requirements);
    }

    /** The built-in default requirements — shown, five lines, the copy the storefront shipped with. */
    public static PartnersRequirements defaults() {
        return new PartnersRequirements(
                KEY,
                true,
                Translations.englishOnly("What we need from you"),
                Translations.englishOnly(
                        "We are selective, because our guests hold us to what we promise them. Nothing here is "
                                + "unusual for a professional operator."),
                List.of(
                        Translations.englishOnly("Valid local operating licence and liability insurance"),
                        Translations.englishOnly("A named contact reachable on the day of travel"),
                        Translations.englishOnly("Published safety procedures for the activity you run"),
                        // Was "free cancellation up to 24 hours before start". The terms now say every experience sets
                        // its own policy and there is no house default, so requiring one flat window of
                        // partners contradicted the contract customers read.
                        Translations.englishOnly(
                                "A clear cancellation policy you will honour, stated before we list you"),
                        Translations.englishOnly("Capacity to confirm or decline a booking within 24 hours")));
    }
}
