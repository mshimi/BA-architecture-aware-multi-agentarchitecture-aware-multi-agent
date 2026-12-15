package com.example.demo.content.internal.domain.pages.layoutpage;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import java.util.List;

/**
 * The <strong>site chrome</strong> — the copy that belongs to no single route: the footer under every page, the
 * cookie consent banner, and the not-found page. Its {@link #key() key} is {@code "layout"}. Served by
 * {@code GET /api/frontend/pages/layout} until an admin saves an override.
 *
 * <p>Like {@code company}, this is not a storefront route and never will be — it is a page key because the section
 * machinery (typed, translatable, hideable, editable in the same console) is exactly what this copy needed, and
 * inventing a second mechanism for it would have been the only alternative.
 *
 * <p>The header is deliberately absent. Its four nav labels already live in the storefront's translation catalogues,
 * which is where interface text belongs; giving them a section too would create a second source for the same words
 * and a way for the two to disagree. What the header was doing wrong — printing a hard-coded wordmark instead of the
 * company's trading name and logo — is fixed by reading the company page, not by adding content here.
 */
public final class LayoutPage extends Page {

    public static final String KEY = "layout";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(SiteFooter.defaults(), CookieBanner.defaults(), NotFoundContent.defaults());
    }
}
