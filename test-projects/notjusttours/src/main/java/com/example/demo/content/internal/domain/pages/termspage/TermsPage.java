package com.example.demo.content.internal.domain.pages.termspage;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.legal.LegalCta;
import com.example.demo.content.internal.domain.pages.seo.SeoMeta;
import java.util.List;

/**
 * The storefront <strong>terms &amp; conditions</strong> page — its {@link #key() key} ({@code "terms"}) and default,
 * ordered {@link Section}s (header → clauses → closing CTA). Served by {@code GET /api/frontend/pages/terms} until an
 * admin saves an override.
 *
 * <p>Until now this document lived as a literal array inside the storefront's own {@code terms/page.tsx}: English
 * only, and changeable only by a developer with a deploy — an awkward property for the one page a company is most
 * likely to be told to correct at short notice.
 */
public final class TermsPage extends Page {

    public static final String KEY = "terms";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(TermsIntro.defaults(), TermsClauses.defaults(), LegalCta.defaults(),
                SeoMeta.of("Terms & Conditions",
                        "The terms that apply when you book excursions and airport transfers — bookings, payment, cancellations, and your rights."));
    }
}
