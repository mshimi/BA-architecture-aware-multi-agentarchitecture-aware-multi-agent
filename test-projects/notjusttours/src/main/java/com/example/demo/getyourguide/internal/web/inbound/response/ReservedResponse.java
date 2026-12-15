package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

/** {@code POST /1/reserve/} -> {@code data}: the hold and when it expires (local time with offset). */
@JsonPropertyOrder({"reservationReference", "reservationExpiration"})
public final class ReservedResponse {

    private final String reservationReference;
    private final String reservationExpiration;

    public ReservedResponse(String reservationReference, String reservationExpiration) {
        this.reservationReference = reservationReference;
        this.reservationExpiration = reservationExpiration;
    }

    public String getReservationReference() {
        return reservationReference;
    }

    public String getReservationExpiration() {
        return reservationExpiration;
    }
}
