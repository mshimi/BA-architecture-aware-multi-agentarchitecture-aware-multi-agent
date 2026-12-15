package com.example.demo.catalog.internal.web.filters;

/**
 * How multiple optional query filters combine on a read endpoint: {@link #AND} keeps only rows matching
 * <em>every</em> given filter, {@link #OR} keeps rows matching <em>any</em> of them. Used by the commercials
 * read filters (e.g. the schedule booking-window vs departure-window filters).
 */
public enum MatchMode {
    AND,
    OR
}