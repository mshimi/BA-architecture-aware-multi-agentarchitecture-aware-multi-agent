package com.example.demo.getyourguide.internal.domain.booking;

/** Operational booking/pickup details, also valid for meeting-point bookings with only notes/language.
 * Never used to select the priced pickup or language configuration. */
public record PickupDetails(
        String hotelName,
        String address,
        String notes,
        String requestedLanguage) {
    /** Compatibility for existing snapshots and callers without a language preference. */
    public PickupDetails(String hotelName,String address,String notes){this(hotelName,address,notes,null);}
}
