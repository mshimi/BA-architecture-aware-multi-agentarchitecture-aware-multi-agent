package com.example.demo.getyourguide.internal.web.inbound.request;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** {@code POST /1/cancel-booking/} — the envelope; the payload is under {@code data}. */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class CancelBookingRequest {

    private final CancelBookingData data;

    @JsonCreator
    public CancelBookingRequest(@JsonProperty("data") CancelBookingData data) {
        this.data = data;
    }

    public CancelBookingData getData() {
        return data;
    }
}
