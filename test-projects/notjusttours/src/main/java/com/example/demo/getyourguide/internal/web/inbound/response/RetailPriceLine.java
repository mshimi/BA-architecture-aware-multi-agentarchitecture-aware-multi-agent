package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

/** One retail price on an availability line — the category price in the currency minor units. */
@JsonPropertyOrder({"category", "price"})
public final class RetailPriceLine {

    private final GygTicketCategory category;
    private final long price;

    public RetailPriceLine(GygTicketCategory category, long price) {
        this.category = category;
        this.price = price;
    }

    public GygTicketCategory getCategory() {
        return category;
    }

    public long getPrice() {
        return price;
    }
}
