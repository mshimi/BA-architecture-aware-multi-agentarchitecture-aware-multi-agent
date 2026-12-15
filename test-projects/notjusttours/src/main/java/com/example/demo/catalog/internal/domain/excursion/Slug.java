package com.example.demo.catalog.internal.domain.excursion;

import jakarta.persistence.Embeddable;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A URL-safe slug for an {@link Excursion} — lowercase ASCII, hyphen-separated, with no diacritics, no
 * leading/trailing/double hyphens (e.g. {@code "sunset-felucca-cruise"}). A value object: every instance is
 * guaranteed to be in canonical form, so the rest of the domain never has to re-check or re-normalise.
 *
 * <p>Two ways in, kept deliberately distinct:
 * <ul>
 *   <li>{@link #from(String)} — <em>derive</em> a slug from a free-text display name (slugify);</li>
 *   <li>{@link #of(String)} — <em>reconstitute</em> an already-canonical slug (read from the DB / a URL),
 *       rejecting anything not in canonical form.</li>
 * </ul>
 *
 * <p>Mapped as a single column via {@code @Embedded} (the {@code value} component → a {@code slug} column,
 * typically {@code unique}); uniqueness across excursions is enforced at the repository/DB level.
 */
@Embeddable
public record Slug(String value) {

    /** Canonical form: one or more lowercase-alphanumeric groups joined by single hyphens. */
    private static final Pattern CANONICAL = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");

    /** Defensive upper bound so a pathological title can't produce an unbounded slug. */
    private static final int MAX_LENGTH = 200;

    public Slug {
        if (value == null || value.length() > MAX_LENGTH || !CANONICAL.matcher(value).matches()) {
            throw new ExcursionException.InvalidSlug("not a canonical slug: " + value);
        }
    }

    /**
     * Reconstitute an already-canonical slug (from the database or a URL path).
     *
     * @throws IllegalArgumentException if {@code slug} is not in canonical form
     */
    public static Slug of(String slug) {
        return new Slug(slug);
    }

    /**
     * Derive a slug from a free-text display name: strip diacritics, lowercase, collapse every run of
     * non-alphanumerics to a single hyphen, trim leading/trailing hyphens, and cap the length.
     *
     * @throws IllegalArgumentException if {@code name} yields no usable characters (e.g. blank or symbols only)
     */
    public static Slug from(String name) {
        String slug = slugify(name);
        if (slug.isEmpty()) {
            throw new ExcursionException.InvalidSlug("cannot derive a slug from: " + name);
        }
        return new Slug(slug);
    }

    private static String slugify(String input) {
        if (input == null) {
            return "";
        }
        String ascii = Normalizer.normalize(input, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        String slug = ascii.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+)|(-+$)", "");
        if (slug.length() <= MAX_LENGTH) {
            return slug;
        }
        // Trim to the limit, then back off to the last hyphen so we never cut a word mid-way.
        String trimmed = slug.substring(0, MAX_LENGTH).replaceAll("-+$", "");
        int lastHyphen = trimmed.lastIndexOf('-');
        return lastHyphen > 0 ? trimmed.substring(0, lastHyphen) : trimmed;
    }

    @Override
    public String toString() {
        return value;
    }
}