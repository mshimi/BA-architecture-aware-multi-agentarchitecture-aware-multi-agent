package com.example.demo.content.internal.domain.pages.transferspage;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.seo.SeoMeta;
import java.util.List;

/**
 * The storefront <strong>transfers</strong> page — its {@link #key() key} ({@code "transfers"}) and default, ordered
 * {@link Section}s (hero → why-book-with-us → trip-categories band → trip-excursions rail). Served by
 * {@code GET /api/frontend/pages/transfers} until an admin saves an override.
 *
 * <p>The {@link SelectedTripCategories} band and the {@link SelectedTripExcursions} rail both ship hidden with no
 * categories pinned — an admin curates each in the editor and toggles it on. Add further sections as they are built
 * (each written as a record in this package and registered in {@code Section}'s {@code @JsonSubTypes}).
 */
public final class TransfersPage extends Page {

    public static final String KEY = "transfers";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(TransfersHero.defaults(), TransfersWhy.defaults(), SelectedTripCategories.defaults(),
                SelectedTripExcursions.defaults(),
                SeoMeta.of("Airport transfers",
                        "Flight-tracked airport and hotel transfers with licensed local drivers, booked in advance."));
    }
}
