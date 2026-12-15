package com.example.demo.support.internal.queries;

import java.util.List;

/** A page of the admin inbox — the matching rows (newest-activity-first, each with a last-message preview) + paging. */
public record InboxPage(List<InboxRowView> rows, long total, int page, int size) {
}
