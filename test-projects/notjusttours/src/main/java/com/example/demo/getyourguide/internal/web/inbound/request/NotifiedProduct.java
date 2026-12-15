package com.example.demo.getyourguide.internal.web.inbound.request;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** The product a notification is about, as GetYourGuide names it. */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class NotifiedProduct {

    private final String productId;
    private final String gygTourOptionId;
    private final String tourOptionTitle;

    @JsonCreator
    public NotifiedProduct(
            @JsonProperty("productId") String productId,
            @JsonProperty("gygTourOptionId") String gygTourOptionId,
            @JsonProperty("tourOptionTitle") String tourOptionTitle) {
        this.productId = productId;
        this.gygTourOptionId = gygTourOptionId;
        this.tourOptionTitle = tourOptionTitle;
    }

    public String getProductId() {
        return productId;
    }

    public String getGygTourOptionId() {
        return gygTourOptionId;
    }

    public String getTourOptionTitle() {
        return tourOptionTitle;
    }
}
