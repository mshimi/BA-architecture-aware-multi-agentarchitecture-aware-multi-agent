package com.example.demo.geography;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;

/**
 * Read models for a location under an area. A sealed interface over the lightweight {@link Summary} and
 * the full {@link Detail}, which embeds the parent area, city and country summaries. Resolve the name with
 * {@link #name(Language)} (English fallback).
 */
public sealed interface LocationView permits LocationView.Summary, LocationView.Detail {

    UUID id();

    String slug();

    LocationType type();

    Translated<String> name();

    /**
     * The denormalized plain-English name — never null (NOT NULL column, aggregate-maintained).
     * Travels as {@code displayName} on the wire ({@code @JsonProperty} on the record components).
     */
    String enName();

    default String name(Language language) {
        return name().get(language);
    }

    /**
     * Lightweight location view (identity + RESOLVED area id + type + display name). GEO REFACTOR:
     * {@code areaId} is the hybrid resolution's answer (polygon containment first, stored fallback) —
     * null when neither can place the location; consumers pricing by area must treat that as
     * "not usable as a pickup yet".
     */
    record Summary(UUID id, UUID areaId, String slug, LocationType type, Translated<String> name,
                   @JsonProperty("displayName") String enName)
            implements LocationView {
    }

    /**
     * Full location view, including the optional contact details (coordinates / address / phone) and the
     * parent area, city and country summaries.
     */
    record Detail(UUID id, String slug, boolean active, LocationType type, Translated<String> name,
                  @JsonProperty("displayName") String enName,
                  Double latitude, Double longitude, String address, String phone,
                  AreaView.Summary area, CityView.Summary city, CountryView.Summary country)
            implements LocationView {
    }
}
