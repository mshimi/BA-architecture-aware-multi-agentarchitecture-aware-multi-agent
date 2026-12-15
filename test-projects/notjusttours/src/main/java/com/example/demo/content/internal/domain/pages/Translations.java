package com.example.demo.content.internal.domain.pages;

import com.example.demo.shared.domain.i18n.Translated;

/**
 * Forwards to {@link com.example.demo.shared.domain.i18n.Translations}, which is where this helper now lives.
 *
 * <p>It was promoted to {@code shared} once a third module wanted it ({@code content} first, then {@code email},
 * then {@code fulfilment}'s voucher copy) — the condition {@code email}'s own duplicate recorded for doing so.
 * This class stays as a forwarder purely so the page defaults that already reference it did not all have to
 * change in the same commit; the behaviour is identical.
 *
 * @deprecated use {@link com.example.demo.shared.domain.i18n.Translations} directly in new code.
 */
@Deprecated(forRemoval = false)
public final class Translations {

    private Translations() {
    }

    /** @see com.example.demo.shared.domain.i18n.Translations#same(String) */
    public static Translated<String> same(String value) {
        return com.example.demo.shared.domain.i18n.Translations.same(value);
    }

    /** @see com.example.demo.shared.domain.i18n.Translations#englishOnly(String) */
    public static Translated<String> englishOnly(String value) {
        return com.example.demo.shared.domain.i18n.Translations.englishOnly(value);
    }

    /** @see com.example.demo.shared.domain.i18n.Translations#of */
    public static Translated<String> of(String en, String de, String ru, String it, String nl, String pl, String uk,
            String es, String cs, String ro, String hu, String fr) {
        return com.example.demo.shared.domain.i18n.Translations.of(en, de, ru, it, nl, pl, uk, es, cs, ro, hu, fr);
    }
}
