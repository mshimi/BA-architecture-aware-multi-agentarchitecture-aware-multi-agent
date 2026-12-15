package com.example.demo.email.domain.template;

import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.i18n.Translations;

/**
 * Forwards to {@link Translations}, which is where this helper now lives.
 *
 * <p>This class used to carry its own copy of the builder, with a Javadoc note that the duplication was
 * deliberate and that "if a third module ever wants it, that is the moment to promote it". {@code fulfilment}'s
 * voucher copy was that third module, so the helper moved to {@code shared} and this became a forwarder — no
 * template default had to change.
 *
 * @deprecated use {@link Translations} directly in new code.
 */
@Deprecated(forRemoval = false)
public final class EmailTranslations {

    private EmailTranslations() {
    }

    /** @see Translations#same(String) */
    public static Translated<String> same(String value) {
        return Translations.same(value);
    }

    /** @see Translations#of */
    public static Translated<String> of(String en, String de, String ru, String it, String nl, String pl, String uk,
            String es, String cs, String ro, String hu, String fr) {
        return Translations.of(en, de, ru, it, nl, pl, uk, es, cs, ro, hu, fr);
    }
}
