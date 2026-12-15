package com.example.demo.getyourguide.internal.domain.product.connection;

import java.time.Instant;
import java.util.UUID;

/** GetYourGuide option identity and local linking audit. */
public record RemoteOptionLink(
        long optionId,
        Instant linkedAt,
        UUID linkedBy) {
}

