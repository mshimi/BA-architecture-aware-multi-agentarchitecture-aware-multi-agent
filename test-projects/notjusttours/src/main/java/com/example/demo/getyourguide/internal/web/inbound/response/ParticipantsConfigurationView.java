package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

/** How many people one booking may carry — {@code max} absent means unlimited. */
@JsonPropertyOrder({"min", "max"})
public final class ParticipantsConfigurationView {

    private final Integer min;
    private final Integer max;

    public ParticipantsConfigurationView(Integer min, Integer max) {
        this.min = min;
        this.max = max;
    }

    public Integer getMin() {
        return min;
    }

    public Integer getMax() {
        return max;
    }
}
