package com.example.demo.content.internal.domain.pages.imprintpage;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.seo.SeoMeta;
import java.util.List;

/**
 * The storefront <strong>imprint</strong> (Impressum) page — its {@link #key() key} ({@code "imprint"}) and default,
 * ordered {@link Section}s (header → fact-card labels → statutory disclosures). Served by
 * {@code GET /api/frontend/pages/imprint} until an admin saves an override.
 *
 * <p>No closing CTA, unlike the other three legal pages: an imprint already ends by telling the reader how to reach
 * the company, so a second "contact us" card would repeat it.
 */
public final class ImprintPage extends Page {

    public static final String KEY = "imprint";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(ImprintIntro.defaults(), ImprintCards.defaults(), ImprintDisclosures.defaults(),
                SeoMeta.of("Imprint", "Company information, registration details and legal contact."));
    }
}
