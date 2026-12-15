package com.example.demo.getyourguide.internal.domain.product.pricing;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.time.Instant;
import java.util.List;

/** Immutable calculated or accepted retail-price snapshot; arithmetic is not implemented. */
public record RetailQuote(
        Currency currency,
        List<PricedParticipantLine> lines,
        Money total,
        Instant quotedAt) {

    public RetailQuote {
        lines = List.copyOf(lines);
    }
}

