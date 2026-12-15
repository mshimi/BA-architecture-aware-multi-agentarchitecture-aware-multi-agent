package com.example.demo.support.internal.domain;

/** What a ticket is about — auto-derived at creation (BOOKING when opened from a booking context, else OTHER), admin-editable. */
public enum TicketCategory {
    BOOKING,
    PAYMENT,
    ACCOUNT,
    FEEDBACK,
    OTHER
}
