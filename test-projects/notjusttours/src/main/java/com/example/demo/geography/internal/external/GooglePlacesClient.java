package com.example.demo.geography.internal.external;

import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The narrow port to Google Places API (New). Two calls only: autocomplete restricted to
 * {@link PlaceBounds our own ground}, and a details fetch whose field mask stays strictly on the
 * ESSENTIALS tier ({@code id,location,types,formattedAddress}) — {@code displayName} is Pro, so the
 * NAME of a place always comes from the autocomplete suggestion the user actually clicked, never from
 * details. Implementations swallow transport failures into empty results: the traveller just sees the
 * database hits, and never learns Google was involved.
 */
public interface GooglePlacesClient {

    boolean configured();

    List<Suggestion> autocomplete(String input, PlaceBounds bounds);

    Optional<PlaceDetails> details(String placeId);

    /** One autocomplete suggestion — the mainText is the only name we will ever have for this place. */
    record Suggestion(String placeId, String mainText, @Nullable String secondaryText, List<String> types) {
    }

    /** The Essentials-tier detail: the coordinates are the point of the whole call. */
    record PlaceDetails(String placeId, double latitude, double longitude, List<String> types,
                        @Nullable String formattedAddress) {
    }
}
