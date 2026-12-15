package com.example.demo.catalog.internal.queries.views;

import com.example.demo.catalog.internal.domain.excursion.content.Highlights;
import com.example.demo.catalog.internal.domain.excursion.content.Itinerary;
import com.example.demo.catalog.internal.domain.excursion.content.LongDescription;
import com.example.demo.catalog.internal.domain.excursion.content.MeetingPoint;
import com.example.demo.catalog.internal.domain.excursion.content.ShortDescription;
import com.example.demo.catalog.internal.domain.excursion.content.Title;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Read-side row for one version of the excursion content history — the projection of an
 * {@code excursion_content_log_entries} row (produced by {@code LogViewJooqRepository}). Each row is a full
 * point-in-time snapshot of the editorial content; ordering by {@code createdAt} descending reads the history
 * newest-first (the first row mirrors what is on the excursion now). The content parts use the same read types
 * as {@link ExcursionRow}'s content block, so the admin content editor and the history render identically.
 */
public record ContentLogRow(
        UUID id,
        UUID excursionId,
        Translated<String> title,
        Translated<String> shortDescription,
        Translated<String> longDescription,
        Translated<String> meetingPointDescription,
        String meetingPointAddress,
        List<Translated<String>> highlights,
        List<ExcursionRow.ItineraryStep> itinerary,
        Set<Language> contentLanguages,
        Instant createdAt) {

    /** Transform the persisted content value objects into read types — the same mapping {@link ExcursionRow} uses. */
    public static ContentLogRow of(UUID id, UUID excursionId, Title title, ShortDescription shortDescription,
            LongDescription longDescription, MeetingPoint meetingPoint, Highlights highlights,
            Itinerary itinerary, Set<Language> contentLanguages, Instant createdAt) {
        return new ContentLogRow(
                id,
                excursionId,
                title == null ? null : ExcursionRow.mapStrings(title.text(), v -> v.value()),
                shortDescription == null ? null : ExcursionRow.mapStrings(shortDescription.text(), v -> v.value()),
                longDescription == null ? null : ExcursionRow.mapStrings(longDescription.text(), v -> v.value()),
                meetingPoint == null ? null : ExcursionRow.mapStrings(meetingPoint.description(), v -> v.value()),
                meetingPoint == null || meetingPoint.address() == null ? null : meetingPoint.address().value(),
                ExcursionRow.mapHighlights(highlights),
                ExcursionRow.mapItinerary(itinerary),
                contentLanguages == null ? Set.of() : contentLanguages,
                createdAt);
    }
}
