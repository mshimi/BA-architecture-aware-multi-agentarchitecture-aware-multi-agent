package com.example.demo.content.internal.domain.pages.privacypage;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.legal.LegalCta;
import com.example.demo.content.internal.domain.pages.seo.SeoMeta;
import java.util.List;

/**
 * The storefront <strong>privacy policy</strong> page — its {@link #key() key} ({@code "privacy"}) and default,
 * ordered {@link Section}s (header → clauses → closing CTA). Served by {@code GET /api/frontend/pages/privacy} until
 * an admin saves an override.
 */
public final class PrivacyPage extends Page {

    public static final String KEY = "privacy";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(PrivacyIntro.defaults(), PrivacyClauses.defaults(), LegalCta.defaults(),
                SeoMeta.of("Privacy Policy",
                        "What personal data we collect when you book, why we use it, who we share it with, and the rights you have over it."));
    }
}
