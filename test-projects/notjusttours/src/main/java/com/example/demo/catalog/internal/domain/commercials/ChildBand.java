package com.example.demo.catalog.internal.domain.commercials;

/**
 * One age band of the excursion's children policy, passed into the month-pricing calendar by the caller (the
 * children policy lives on the {@code Excursion} aggregate, which the commercials side never reads beyond its
 * narrow port). {@code percentage} is the share of the adult price a child in this band pays.
 */
public record ChildBand(String label, int ageFrom, int ageTo, int percentage) {}
