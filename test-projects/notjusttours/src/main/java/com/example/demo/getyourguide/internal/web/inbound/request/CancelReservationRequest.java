package com.example.demo.getyourguide.internal.web.inbound.request;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** {@code POST /1/cancel-reservation/} — the envelope; the payload is under {@code data}. */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class CancelReservationRequest {

    private final CancelReservationData data;

    @JsonCreator
    public CancelReservationRequest(@JsonProperty("data") CancelReservationData data) {
        this.data = data;
    }

    public CancelReservationData getData() {
        return data;
    }
}
