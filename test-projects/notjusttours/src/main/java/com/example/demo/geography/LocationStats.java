package com.example.demo.geography;

/**
 * Admin dashboard overview for locations (a leaf level): the {@code locations} counts, either across the whole
 * catalog or — when the request is scoped to an area — for that area.
 */
public record LocationStats(Counts locations) {
}
