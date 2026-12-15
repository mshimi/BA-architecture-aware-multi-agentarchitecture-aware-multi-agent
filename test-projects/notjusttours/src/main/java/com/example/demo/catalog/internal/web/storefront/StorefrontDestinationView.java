package com.example.demo.catalog.internal.web.storefront;

import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;

/**
 * A homepage "destination" card: a city that has currently-live excursions, with its translated name, its country,
 * an optional cover image ({@code coverImageId} — a loose media id, served at {@code /api/media/{id}}) and how many
 * live excursions it offers. Catalog owns the excursion→city link and the live count; geography owns the name,
 * country and image.
 */
public record StorefrontDestinationView(
        UUID cityId,
        String slug,
        Translated<String> name,
        UUID countryId,
        Translated<String> countryName,
        UUID coverImageId,
        int excursionCount) {
}
