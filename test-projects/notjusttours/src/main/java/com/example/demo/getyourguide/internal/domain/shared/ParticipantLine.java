package com.example.demo.getyourguide.internal.domain.shared;

import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory;

/** Requested ticket quantity; groupSize is present for group ticket requests. */
public record ParticipantLine(
        TicketCategory category,
        int count,
        Integer groupSize) {
}

