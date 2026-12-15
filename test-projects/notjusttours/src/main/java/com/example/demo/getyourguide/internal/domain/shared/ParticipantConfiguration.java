package com.example.demo.getyourguide.internal.domain.shared;

import java.util.List;

/** Immutable requested party configuration. */
public record ParticipantConfiguration(
        List<ParticipantLine> lines) {

    public ParticipantConfiguration {
        lines = List.copyOf(lines);
    }
}

