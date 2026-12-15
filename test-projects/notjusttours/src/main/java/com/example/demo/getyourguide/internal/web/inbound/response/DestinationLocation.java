package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

/** Where the product runs — the UN/LOCODE city name and the ISO 3166-1 alpha-3 country. */
@JsonPropertyOrder({"city", "country"})
public final class DestinationLocation {

    private final String city;
    private final String country;

    public DestinationLocation(String city, String country) {
        this.city = city;
        this.country = country;
    }

    public String getCity() {
        return city;
    }

    public String getCountry() {
        return country;
    }
}
