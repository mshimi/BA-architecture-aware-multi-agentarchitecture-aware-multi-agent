package com.example.demo.excursionref.internal.application;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.Slugs;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The English text a slug/code is derived from. The request-level {@code @RequiredLanguages(REQUIRED)}
 * constraint validates against the <em>live, admin-configurable</em> required set, which is not
 * structurally guaranteed to contain English — and {@code Translated.get(ENGLISH)} throws an unmapped
 * {@code IllegalStateException} (a 500) when it is absent. Deriving through this helper turns the same
 * gap into an {@code IllegalArgumentException}, which the shared advice maps to a 400 naming the rule.
 */
final class RequiredEnglish {

    private RequiredEnglish() {
    }

    /** The non-blank English value of {@code text}, or a 400-mapped rejection naming {@code what}. */
    static String of(Translated<String> text, String what) {
        return text.getExact(Language.ENGLISH)
                .filter(value -> !value.isBlank())
                .orElseThrow(() -> new IllegalArgumentException(
                        "an English " + what + " is required — the slug is derived from it"));
    }

    /**
     * The slug/code derived from the English {@code what}. A name of only non-Latin script or symbols
     * normalizes to nothing; that used to surface as the aggregate's misleading "slug is required" —
     * this names the actual rule instead (D5).
     */
    static String slugOf(Translated<String> text, String what) {
        String slug = Slugs.from(of(text, what));
        if (slug.isBlank()) {
            throw new IllegalArgumentException(
                    "the English " + what + " must contain Latin letters or digits — the slug is derived from it");
        }
        return slug;
    }
}
