package com.example.demo.getyourguide.internal.domain.product.pricing;

import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory;
import com.example.demo.shared.domain.money.Money;

/** Accepted retail amounts for one participant/group line. */
public record PricedParticipantLine(
        TicketCategory category,
        int count,
        Integer groupSize,
        Money unitRetailPrice,
        Money total) {
}

