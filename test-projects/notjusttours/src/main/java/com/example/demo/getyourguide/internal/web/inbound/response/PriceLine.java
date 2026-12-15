package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

/** A price on a pricing-category line, minor units. */
@JsonPropertyOrder({"priceType", "price", "currency"})
public final class PriceLine {

    private final GygPriceType priceType;
    private final long price;
    private final String currency;

    public PriceLine(GygPriceType priceType, long price, String currency) {
        this.priceType = priceType;
        this.price = price;
        this.currency = currency;
    }

    public GygPriceType getPriceType() {
        return priceType;
    }

    public long getPrice() {
        return price;
    }

    public String getCurrency() {
        return currency;
    }
}
