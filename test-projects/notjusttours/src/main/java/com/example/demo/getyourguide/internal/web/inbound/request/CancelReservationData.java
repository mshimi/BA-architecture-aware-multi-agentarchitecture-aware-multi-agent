package com.example.demo.getyourguide.internal.web.inbound.request;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** The cancel-reservation payload: which hold, by our reference and theirs. */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class CancelReservationData {

    private final String gygBookingReference;
    private final String reservationReference;
    private final String gygActivityReference;

    @JsonCreator
    public CancelReservationData(
            @JsonProperty("gygBookingReference") String gygBookingReference,
            @JsonProperty("reservationReference") String reservationReference,
            @JsonProperty("gygActivityReference") String gygActivityReference) {
        this.gygBookingReference = gygBookingReference;
        this.reservationReference = reservationReference;
        this.gygActivityReference = gygActivityReference;
    }

    public String getGygBookingReference() {
        return gygBookingReference;
    }

    public String getReservationReference() {
        return reservationReference;
    }

    public String getGygActivityReference() {
        return gygActivityReference;
    }
}
