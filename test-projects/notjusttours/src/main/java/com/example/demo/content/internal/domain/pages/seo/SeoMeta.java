package com.example.demo.content.internal.domain.pages.seo;

import com.example.demo.content.internal.domain.pages.Image;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * What a page says about itself to a search engine and a link preview: its {@code title}, its {@code description}
 * and the {@code shareImage} a social card renders. Stable {@link #key()} is {@code "seo"}.
 *
 * <p>One section type reused across every page rather than a field on each — the same arrangement that lets a single
 * {@code authAside} serve seven auth pages. Each page holds its own instance with its own copy, so an admin edits
 * a page's search listing where they edit the page.
 *
 * <p>These were previously {@code export const metadata} literals in each route file: English regardless of the
 * visitor's language, and unchangeable without a deploy. That made the one piece of copy whose whole job is to be
 * rewritten and measured the least rewritable thing on the page.
 *
 * <p>Ships {@link #visible()} {@code true} but is never <em>rendered</em>: visibility here means "use this", and an
 * admin who hides it gets the route's own fallback title back. The share image is null until one is uploaded.
 */
public record SeoMeta(String key, boolean visible, Translated<String> title, Translated<String> description,
        Image shareImage) implements Section {

    /** The stable section key for a page's search metadata. */
    public static final String KEY = "seo";

    /** Metadata for one page. {@code title} and {@code description} are the copy a search result shows. */
    public static SeoMeta of(String title, String description) {
        return new SeoMeta(KEY, true, Translations.englishOnly(title), Translations.englishOnly(description), null);
    }
}
