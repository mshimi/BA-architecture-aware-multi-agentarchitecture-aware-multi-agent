package com.example.demo.getyourguide.internal.web.inbound.request;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** The reserve payload: which product, which slot, what is held, and their booking reference. */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class ReserveData {

    private final String productId;
    private final String dateTime;
    private final List<BookingItemData> bookingItems;
    private final String gygBookingReference;
    private final String gygActivityReference;

    @JsonCreator
    public ReserveData(
            @JsonProperty("productId") String productId,
            @JsonProperty("dateTime") String dateTime,
            @JsonProperty("bookingItems") List<BookingItemData> bookingItems,
            @JsonProperty("gygBookingReference") String gygBookingReference,
            @JsonProperty("gygActivityReference") String gygActivityReference) {
        this.productId = productId;
        this.dateTime = dateTime;
        this.bookingItems = bookingItems;
        this.gygBookingReference = gygBookingReference;
        this.gygActivityReference = gygActivityReference;
    }

    public String getProductId() {
        return productId;
    }

    public String getDateTime() {
        return dateTime;
    }

    public List<BookingItemData> getBookingItems() {
        return bookingItems;
    }

    public String getGygBookingReference() {
        return gygBookingReference;
    }

    public String getGygActivityReference() {
        return gygActivityReference;
    }
}
