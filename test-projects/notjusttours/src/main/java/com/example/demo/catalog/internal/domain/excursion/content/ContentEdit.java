package com.example.demo.catalog.internal.domain.excursion.content;

import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * A partial edit of an {@link ExcursionContent}: each field is optional and a {@code null} means "leave this
 * part unchanged". Applied by {@link ExcursionContent#apply} in one shot.
 *
 * <p>The {@link #title} both sets the title and, when the content does not exist yet, seeds the content block;
 * every other field requires the content to already exist (else
 * {@link com.example.demo.catalog.internal.domain.excursion.ExcursionException.ContentNotInitialized}).
 * The convenience {@code of…} factories keep single-field edits readable at the call site.
 */
public record ContentEdit(
        Translated<String> title,
        Translated<String> shortDescription,
        Translated<String> longDescription,
        Translated<String> meetingPointDescription,
        String meetingPointAddress,
        List<Translated<String>> highlights,
        List<ItineraryStep.Texts> itinerary) {

    public static ContentEdit ofTitle(Translated<String> title) {
        return new ContentEdit(title, null, null, null, null, null, null);
    }

    public static ContentEdit ofShortDescription(Translated<String> shortDescription) {
        return new ContentEdit(null, shortDescription, null, null, null, null, null);
    }

    public static ContentEdit ofLongDescription(Translated<String> longDescription) {
        return new ContentEdit(null, null, longDescription, null, null, null, null);
    }

    public static ContentEdit ofMeetingPoint(Translated<String> descriptions, String address) {
        return new ContentEdit(null, null, null, descriptions, address, null, null);
    }

    public static ContentEdit ofHighlights(List<Translated<String>> highlights) {
        return new ContentEdit(null, null, null, null, null, highlights, null);
    }

    public static ContentEdit ofItinerary(List<ItineraryStep.Texts> itinerary) {
        return new ContentEdit(null, null, null, null, null, null, itinerary);
    }
}