package com.example.demo.catalog.internal.queries.views;

import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;

/**
 * The <strong>naming</strong> projection of an {@code excursions} row — id, canonical slug and per-language
 * title, and nothing else. Backs the {@code ExcursionTitleQueries} port.
 *
 * <p>Deliberately not an {@link ExcursionRow}: a caller that only wants to print a name would otherwise pull
 * every jsonb content block on the row (itinerary, descriptions, media, policies) and drop all of it. Three
 * columns keep the read proportionate to the question.
 */
public record ExcursionTitleRow(UUID id, String slug, Translated<String> title) {
}
