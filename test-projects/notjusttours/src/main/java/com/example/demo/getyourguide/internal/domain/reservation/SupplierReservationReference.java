package com.example.demo.getyourguide.internal.domain.reservation;

/** Stable supplier-side reservation identity, distinct from the remote booking reference. */
public record SupplierReservationReference(
        String value) {
}

