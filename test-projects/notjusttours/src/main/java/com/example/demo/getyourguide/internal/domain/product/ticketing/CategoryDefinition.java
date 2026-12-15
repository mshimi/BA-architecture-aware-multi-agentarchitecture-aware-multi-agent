package com.example.demo.getyourguide.internal.domain.product.ticketing;

import com.example.demo.getyourguide.internal.domain.shared.QuantityRange;

/** Category-to-source pricing mapping; ages may be absent for non-age-based categories. */
public record CategoryDefinition(
        TicketCategory category,
        AgeRange ages,
        QuantityRange ticketsPerBooking,
        SourceFare sourceFare) {
}

