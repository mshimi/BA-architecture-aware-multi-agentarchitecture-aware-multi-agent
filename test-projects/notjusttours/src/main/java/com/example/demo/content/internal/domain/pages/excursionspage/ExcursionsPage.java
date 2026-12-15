package com.example.demo.content.internal.domain.pages.excursionspage;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.seo.SeoMeta;
import java.util.List;

/**
 * The storefront <strong>excursions</strong> listing page — its {@link #key() key} ({@code "excursions"}) and default,
 * ordered {@link Section}s. Served by {@code GET /api/frontend/pages/excursions} until an admin saves an override.
 *
 * <p>Currently ships one section — the {@link ExcursionsHero} navy banner. Add further sections as they are built
 * (each written as a record in this package and registered in {@code Section}'s {@code @JsonSubTypes}).
 */
public final class ExcursionsPage extends Page {

    public static final String KEY = "excursions";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(ExcursionsHero.defaults(),
                SeoMeta.of("Excursions",
                        "Browse handpicked day trips, diving, safaris and private tours — with free cancellation on most."));
    }
}
