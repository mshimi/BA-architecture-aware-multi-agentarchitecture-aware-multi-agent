package com.example.demo.geography;

/**
 * Admin dashboard overview for sites (a leaf level): the {@code sites} counts, either across the whole catalog or
 * — when the request is scoped to a country — for that country.
 */
public record SiteStats(Counts sites) {
}
