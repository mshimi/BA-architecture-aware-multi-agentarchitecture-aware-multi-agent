package com.example.demo.getyourguide.internal.domain.booking;

import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory;
import java.time.Instant;

/** Immutable issued-ticket value; redeemedAt is absent before redemption. */
public record Ticket(
        TicketCategory category,
        String code,
        TicketCodeType codeType,
        Instant redeemedAt) {
}

