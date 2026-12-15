package com.example.demo.admin.internal.queries;

import com.example.demo.admin.internal.domain.admin.AdminStatus;

/**
 * The admin list's filters: a case-insensitive {@code query} over email and display name (blank ⇒ none), an
 * optional {@code status} (null ⇒ both), a {@link Sort}, and paging ({@code page} clamped to ≥ 0; {@code size ≤ 0}
 * ⇒ the default, capped at {@link #MAX_SIZE}). Sort tokens are named for what the user picks, not for a column.
 */
public record AdminSearch(String query, AdminStatus status, Sort sort, int page, int size) {

    public static final int MAX_SIZE = 200;
    private static final int DEFAULT_SIZE = 20;

    public AdminSearch {
        query = query == null || query.isBlank() ? null : query.trim();
        sort = sort == null ? Sort.NAME_ASC : sort;
        page = Math.max(0, page);
        size = size <= 0 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
    }

    /** The zero-based row offset of this page. */
    public int offset() {
        return page * size;
    }

    /** What the list can be ordered by. */
    public enum Sort {
        NAME_ASC,
        EMAIL_ASC,
        CREATED_DESC,
        CREATED_ASC
    }
}
