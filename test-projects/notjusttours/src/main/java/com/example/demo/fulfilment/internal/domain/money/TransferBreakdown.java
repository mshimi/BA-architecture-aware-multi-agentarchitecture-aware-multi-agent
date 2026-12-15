package com.example.demo.fulfilment.internal.domain.money;

/**
 * How a drive's price was arrived at — one price for the whole party, because a drive costs what it costs
 * whoever is in the car. A transfer is never discounted.
 *
 * <p>A record because it is stored as JSONB.
 */
public record TransferBreakdown(MarkedUpPrice price) {

    public static TransferBreakdown of(MarkedUpPrice price) {
        return new TransferBreakdown(price);
    }
}
