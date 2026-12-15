package com.example.demo.support.internal.domain;

/** The kinds of admin metadata mutation recorded in the per-ticket audit log ({@link TicketAuditEntry}). */
public enum TicketAuditType {
    CLOSED,
    PRIORITY_CHANGED,
    CATEGORY_CHANGED,
    BOOKING_LINK_CHANGED,
    ASSIGNED,
    SUBJECT_EDITED
}
