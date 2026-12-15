package com.example.demo.getyourguide.internal.domain.product.connection;

import java.time.Instant;
import java.util.UUID;

/** GetYourGuide activity identity and local linking audit. */
public record RemoteActivityLink(
        long activityId,
        Instant linkedAt,
        UUID linkedBy) {
}

