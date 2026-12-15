package com.example.demo.getyourguide.internal.web.inbound.request;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * One booking item as GetYourGuide sends it: a person category with a count, or a {@code GROUP} with its
 * {@code groupSize}; {@code retailPrice} (minor units) only on {@code book}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class BookingItemData {

    private final String category;
    private final Integer count;
    private final Integer groupSize;
    private final Long retailPrice;

    @JsonCreator
    public BookingItemData(
            @JsonProperty("category") String category,
            @JsonProperty("count") Integer count,
            @JsonProperty("groupSize") Integer groupSize,
            @JsonProperty("retailPrice") Long retailPrice) {
        this.category = category;
        this.count = count;
        this.groupSize = groupSize;
        this.retailPrice = retailPrice;
    }

    public String getCategory() {
        return category;
    }

    public Integer getCount() {
        return count;
    }

    public Integer getGroupSize() {
        return groupSize;
    }

    public Long getRetailPrice() {
        return retailPrice;
    }
}
