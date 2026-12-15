package com.example.demo.geography;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The Google-backed place lookup (GEO REFACTOR). {@link #search} answers from OUR catalog first and
 * quietly reaches for Google Places autocomplete only when the catalog has too few hotel hits —
 * suggestions come back as {@link PlaceView}s with a {@code ref} instead of an id, indistinguishable
 * in shape from catalog rows. {@link #select} redeems such a ref: the place is adopted into the
 * catalog (details fetched, location persisted, ACTIVE) and answered with OUR data and OUR id — the
 * same ref always resolves to the same location afterwards. The client never learns Google is behind
 * any of it, and every adoption makes the next search less likely to need Google at all.
 */
public interface PlaceLookupUseCase {

    /**
     * Catalog search with the silent Google fallback. {@code clientKey} identifies the caller (IP)
     * for the quota — an exhausted quota degrades to catalog-only results, never an error.
     */
    List<PlaceView> search(PlaceSearch criteria, int limit, String clientKey);

    /**
     * Adopt the place behind {@code ref} (idempotent — an already-adopted ref returns the existing
     * location). Throws {@link GeographyException.PlaceRefUnknown} when the ref cannot be resolved
     * (unknown/expired, or the lookup budget is spent).
     */
    PlaceView select(Select command);

    record Select(
            @NotBlank String ref,
            /** The display text the client showed for the suggestion — the fallback name if the server no longer remembers it. */
            @Size(max = 200) @Nullable String name,
            @NotBlank String clientKey) {
    }
}
