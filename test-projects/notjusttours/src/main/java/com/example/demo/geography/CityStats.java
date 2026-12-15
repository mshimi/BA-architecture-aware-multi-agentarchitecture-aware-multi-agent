package com.example.demo.geography;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Admin dashboard overview for cities: the global {@code cities} counts, plus — when the request is scoped to a
 * city — that city's {@code areas} counts. {@code areas} is omitted (null) when no city filter is supplied.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CityStats(Counts cities, Counts areas) {
}
