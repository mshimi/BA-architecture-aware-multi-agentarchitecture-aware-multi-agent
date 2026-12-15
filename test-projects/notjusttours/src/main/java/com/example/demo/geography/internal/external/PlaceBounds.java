package com.example.demo.geography.internal.external;

/**
 * The rectangle every Google autocomplete request is restricted to — the bounding box over ALL drawn
 * city polygons (computed and cached by {@code GeographyDetailCache.placesBounds()}, evicted with the
 * city caches). Google never suggests places outside the business's own ground; no drawn cities means
 * no rectangle means no Google.
 */
public record PlaceBounds(double latMin, double lngMin, double latMax, double lngMax) {

    public PlaceBounds {
        if (latMin > latMax || lngMin > lngMax) {
            throw new IllegalArgumentException("bounds corners are inverted");
        }
    }
}
