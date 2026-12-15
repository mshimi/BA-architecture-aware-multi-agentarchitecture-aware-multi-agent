package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

/** The configuration block of the product-details answer. */
@JsonPropertyOrder({"participantsConfiguration"})
public final class ProductConfiguration {

    private final ParticipantsConfigurationView participantsConfiguration;

    public ProductConfiguration(ParticipantsConfigurationView participantsConfiguration) {
        this.participantsConfiguration = participantsConfiguration;
    }

    public ParticipantsConfigurationView getParticipantsConfiguration() {
        return participantsConfiguration;
    }
}
