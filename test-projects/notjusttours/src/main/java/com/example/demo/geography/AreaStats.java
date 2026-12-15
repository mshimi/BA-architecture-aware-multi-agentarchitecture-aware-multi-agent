package com.example.demo.geography;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Admin dashboard overview for areas: the global {@code areas} counts, plus — when the request is scoped to an
 * area — that area's {@code locations} counts. {@code locations} is omitted (null) when no area filter is supplied.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AreaStats(Counts areas, Counts locations) {
}
