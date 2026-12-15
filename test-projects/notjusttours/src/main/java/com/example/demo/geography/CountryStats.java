package com.example.demo.geography;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Admin dashboard overview for countries: the global {@code countries} counts, plus — when the request is scoped
 * to a country — that country's {@code cities} counts. {@code cities} is omitted (null) when no country filter is
 * supplied.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CountryStats(Counts countries, Counts cities) {
}
