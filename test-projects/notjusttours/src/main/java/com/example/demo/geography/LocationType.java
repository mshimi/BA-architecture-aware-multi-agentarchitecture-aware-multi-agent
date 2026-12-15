package com.example.demo.geography;

/**
 * Kind of a {@code Location}. GEO REFACTOR: extended beyond the original four to mirror the kinds
 * Google Places reports for adopted places (mapping in {@code GooglePlaceTypes}). Any value added
 * here MUST be mirror-added to fulfilment's private copy ({@code fulfilment.internal.domain.service
 * .LocationType}) — bookings freeze the type BY NAME and an unknown name breaks the snapshot mapping.
 */
public enum LocationType {
    HOTEL,
    RESTAURANT,
    AIRPORT,
    PORT,
    APARTMENT,
    GUEST_HOUSE,
    HOSTEL,
    MALL,
    MARINA,
    ATTRACTION
}
