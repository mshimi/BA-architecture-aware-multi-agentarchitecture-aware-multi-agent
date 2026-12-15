package com.example.demo.getyourguide.internal.web.inbound.request;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** The cancel-booking payload: which booking, by our reference and theirs. */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class CancelBookingData {

    private final String bookingReference;
    private final String gygBookingReference;
    private final String productId;

    @JsonCreator
    public CancelBookingData(
            @JsonProperty("bookingReference") String bookingReference,
            @JsonProperty("gygBookingReference") String gygBookingReference,
            @JsonProperty("productId") String productId) {
        this.bookingReference = bookingReference;
        this.gygBookingReference = gygBookingReference;
        this.productId = productId;
    }

    public String getBookingReference() {
        return bookingReference;
    }

    public String getGygBookingReference() {
        return gygBookingReference;
    }

    public String getProductId() {
        return productId;
    }
}
