package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

/** One add-on of a product — type, retail price in minor units, and its distinguishing description. */
@JsonPropertyOrder({"addonType", "retailPrice", "currency", "addonDescription"})
public final class AddonLine {

    private final GygAddonType addonType;
    private final long retailPrice;
    private final String currency;
    private final String addonDescription;

    public AddonLine(GygAddonType addonType, long retailPrice, String currency, String addonDescription) {
        this.addonType = addonType;
        this.retailPrice = retailPrice;
        this.currency = currency;
        this.addonDescription = addonDescription;
    }

    public GygAddonType getAddonType() {
        return addonType;
    }

    public long getRetailPrice() {
        return retailPrice;
    }

    public String getCurrency() {
        return currency;
    }

    public String getAddonDescription() {
        return addonDescription;
    }
}
