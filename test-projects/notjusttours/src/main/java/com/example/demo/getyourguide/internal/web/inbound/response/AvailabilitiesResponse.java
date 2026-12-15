package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import java.util.List;

/** {@code GET /1/get-availabilities/} -> {@code data}. */
@JsonPropertyOrder({"availabilities"})
public final class AvailabilitiesResponse {

    private final List<AvailabilityLine> availabilities;

    public AvailabilitiesResponse(List<AvailabilityLine> availabilities) {
        this.availabilities = List.copyOf(availabilities);
    }

    public List<AvailabilityLine> getAvailabilities() {
        return availabilities;
    }
}
