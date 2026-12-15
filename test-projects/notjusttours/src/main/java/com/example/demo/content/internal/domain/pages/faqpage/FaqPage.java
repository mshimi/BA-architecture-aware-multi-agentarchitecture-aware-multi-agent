package com.example.demo.content.internal.domain.pages.faqpage;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.seo.SeoMeta;
import java.util.List;

/**
 * The storefront <strong>FAQ</strong> page — its {@link #key() key} ({@code "faq"}) and default {@link Section}s
 * (just the {@link FaqHero}). Served by {@code GET /api/frontend/pages/faq} until an admin saves an override.
 *
 * <p>Deliberately a one-section page: the questions are <em>data</em>, not content. The storefront fetches them
 * separately from {@code GET /api/frontend/faqs/search} — filtered by category and free text — so an admin curates
 * the questions in the FAQ library and only the surrounding copy here. That also keeps a growing FAQ store out of
 * the page's single {@code jsonb} document.
 */
public final class FaqPage extends Page {

    public static final String KEY = "faq";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(FaqHero.defaults(),
                SeoMeta.of("Help centre",
                        "Answers on bookings, payment, cancellations and how airport pickups work."));
    }
}
