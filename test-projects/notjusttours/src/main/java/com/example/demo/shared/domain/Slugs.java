package com.example.demo.shared.domain;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Derives URL-safe slugs from a display name: lowercase, ASCII, hyphen-separated (diacritics stripped,
 * runs of non-alphanumerics collapsed to a single hyphen, no leading/trailing hyphens). A null or blank
 * input yields {@code ""} — callers that require a non-empty slug check and reject it themselves (see
 * {@code Supplier.register}).
 *
 * <p>Shared-kernel home of what used to be four byte-identical copies (excursionref, geography, supplier,
 * transferref) — cross-module {@code internal} imports are forbidden, so every module that needed a slug
 * copied it again. Catalog's {@code Slug} value object stays separate on purpose: it adds a canonical-form
 * invariant and a length cap with word-boundary back-off, which are its own rules, not this helper's.
 */
public final class Slugs {

    private Slugs() {
    }

    public static String from(String input) {
        if (input == null || input.isBlank()) {
            return "";
        }
        String ascii = Normalizer.normalize(input, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return ascii.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+)|(-+$)", "");
    }
}
