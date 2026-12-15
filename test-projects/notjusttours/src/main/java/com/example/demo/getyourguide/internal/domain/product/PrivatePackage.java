package com.example.demo.getyourguide.internal.domain.product;
/** One fixed-price exclusive service, admitting one through maximumParticipants people. */
public record PrivatePackage(int maximumParticipants) {
    public PrivatePackage {
        if(maximumParticipants<1 || maximumParticipants>100) throw new IllegalArgumentException("Private package maximum must be 1–100 people");
    }
}
