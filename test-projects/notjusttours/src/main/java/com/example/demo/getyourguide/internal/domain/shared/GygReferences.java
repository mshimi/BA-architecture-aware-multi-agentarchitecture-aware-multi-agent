package com.example.demo.getyourguide.internal.domain.shared;

/** Remote booking references; activity reference may be absent and booking reference is not globally unique. */
public record GygReferences(
        String bookingReference,
        String activityReference) {
}

