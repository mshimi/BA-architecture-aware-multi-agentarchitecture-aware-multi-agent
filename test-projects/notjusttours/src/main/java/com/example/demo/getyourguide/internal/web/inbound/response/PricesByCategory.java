package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import java.util.List;

/** Price over API: the charged lines riding on an availability line, minor units. */
@JsonPropertyOrder({"retailPrices"})
public final class PricesByCategory {

    private final List<RetailPriceLine> retailPrices;

    public PricesByCategory(List<RetailPriceLine> retailPrices) {
        this.retailPrices = List.copyOf(retailPrices);
    }

    public List<RetailPriceLine> getRetailPrices() {
        return retailPrices;
    }
}
