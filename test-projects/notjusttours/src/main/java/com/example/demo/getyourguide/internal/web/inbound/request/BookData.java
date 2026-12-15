package com.example.demo.getyourguide.internal.web.inbound.request;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * The book payload: the reservation to confirm, the items with what GetYourGuide charged, the travellers,
 * and the operational extras (hotel, language, comment). {@code addonItems} arrive too on products with
 * add-ons and are deliberately ignored — add-ons are not persisted on our side.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class BookData {

    private final String productId;
    private final String reservationReference;
    private final String gygBookingReference;
    private final String gygActivityReference;
    private final String currency;
    private final String dateTime;
    private final List<BookingItemData> bookingItems;
    private final String language;
    private final List<TravelerData> travelers;
    private final String travelerHotel;
    private final String comment;
    private final List<java.util.Map<String,Object>> addonItems;

    @JsonCreator
    public BookData(
            @JsonProperty("productId") String productId,
            @JsonProperty("reservationReference") String reservationReference,
            @JsonProperty("gygBookingReference") String gygBookingReference,
            @JsonProperty("gygActivityReference") String gygActivityReference,
            @JsonProperty("currency") String currency,
            @JsonProperty("dateTime") String dateTime,
            @JsonProperty("bookingItems") List<BookingItemData> bookingItems,
            @JsonProperty("language") String language,
            @JsonProperty("travelers") List<TravelerData> travelers,
            @JsonProperty("travelerHotel") String travelerHotel,
            @JsonProperty("comment") String comment,
            @JsonProperty("addonItems") List<java.util.Map<String,Object>> addonItems) {
        this.productId = productId;
        this.reservationReference = reservationReference;
        this.gygBookingReference = gygBookingReference;
        this.gygActivityReference = gygActivityReference;
        this.currency = currency;
        this.dateTime = dateTime;
        this.bookingItems = bookingItems;
        this.language = language;
        this.travelers = travelers;
        this.travelerHotel = travelerHotel;
        this.comment = comment;
        this.addonItems = addonItems;
    }

    public List<java.util.Map<String,Object>> getAddonItems() { return addonItems; }

    public String getProductId() {
        return productId;
    }

    public String getReservationReference() {
        return reservationReference;
    }

    public String getGygBookingReference() {
        return gygBookingReference;
    }

    public String getGygActivityReference() {
        return gygActivityReference;
    }

    public String getCurrency() {
        return currency;
    }

    public String getDateTime() {
        return dateTime;
    }

    public List<BookingItemData> getBookingItems() {
        return bookingItems;
    }

    public String getLanguage() {
        return language;
    }

    public List<TravelerData> getTravelers() {
        return travelers;
    }

    public String getTravelerHotel() {
        return travelerHotel;
    }

    public String getComment() {
        return comment;
    }
}
