package com.example.demo.getyourguide.internal.domain.shared;

/** Channel cancellation terms frozen with a reservation rather than looked up after sale. */
public record ChannelBookingTerms(
        String cancellationPolicyReference,
        String cancellationTerms,
        boolean redemptionBlocksCancellation) {
}

