package com.example.demo.catalog.internal.web.inputs;

/**
 * The excursion's time-zone override.
 *
 * <p>{@code null} or blank clears it, so the excursion follows its city — which is what nearly every excursion
 * should do. Deliberately unvalidated here beyond being a string: the aggregate resolves it against the JDK's
 * zone database and rejects anything it does not know, so there is one place that decides what a real zone is.
 */
public record SetZoneOverrideRequest(String zoneId) {
}
