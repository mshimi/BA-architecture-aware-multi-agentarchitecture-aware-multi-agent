package com.example.demo.content.internal.domain.pages.cookiespage;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.legal.LegalCta;
import com.example.demo.content.internal.domain.pages.seo.SeoMeta;
import java.util.List;

/**
 * The storefront <strong>cookie policy</strong> page — its {@link #key() key} ({@code "cookies"}) and default, ordered
 * {@link Section}s (header → clauses → the table of cookies → closing CTA). Served by
 * {@code GET /api/frontend/pages/cookies} until an admin saves an override.
 */
public final class CookiesPage extends Page {

    public static final String KEY = "cookies";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(CookiesIntro.defaults(), CookiesClauses.defaults(), CookieTable.defaults(), LegalCta.defaults(),
                SeoMeta.of("Cookie Policy",
                        "Which cookies we set, what each one does, how long it lasts, and how to change your choice at any time."));
    }
}
