package com.example.demo.getyourguide.internal.domain.product.pricing;

import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory;
import com.example.demo.getyourguide.internal.domain.shared.QuantityRange;
import com.example.demo.shared.domain.money.Money;

/** Complete channel retail price per ticket/group; participantTier may be absent when untiered. */
public record CategoryRetailPrice(
        TicketCategory category,
        Money unitPrice,
        QuantityRange participantTier) {
}

