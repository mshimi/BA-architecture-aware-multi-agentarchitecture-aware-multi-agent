package com.example.demo.excursionref;

/**
 * All admin list search / filter / paging criteria for the {@code excursionref} module, grouped as one
 * nested record per aggregate. Each carries the common knobs — a case-insensitive {@code query} (matched
 * against the aggregate's slug/code and text; {@code null}/blank ⇒ no text filter), an optional
 * {@code active} tri-state ({@code null} ⇒ both), a nested {@code Sort} field, a {@code desc} direction, and
 * {@code page}/{@code size} (page clamped to ≥0 by the reader; {@code size ≤ 0} ⇒ the default 20, capped
 * at 100 — Q3) — plus that aggregate's own filters.
 */
public interface ExcursionRefSearch {

    /** @param query/active/sort/desc/page/size the common knobs ({@code query} matches slug + any name translation). */
    record Category(String query, Boolean active, Sort sort, boolean desc, int page, int size) {

        /** Sortable fields for the category list. */
        public enum Sort {
            SLUG,
            SORT_ORDER
        }
    }

    /** @param query the common knobs; {@code query} matches slug + the English name. */
    record Tag(String query, Boolean active, Sort sort, boolean desc, int page, int size) {

        /** Sortable fields for the tag list. */
        public enum Sort {
            SLUG,
            NAME
        }
    }

    /** @param type restrict to one {@link InfoType}; {@code null} ⇒ all. {@code query} matches any text translation. */
    record InfoItem(String query, Boolean active, InfoType type, Sort sort, boolean desc, int page, int size) {

        /** Sortable fields for the info-item list. */
        public enum Sort {
            SORT_ORDER,
            TYPE
        }
    }

    /** @param query the common knobs; {@code query} matches slug + any label translation. */
    record ReviewPoint(String query, Boolean active, Sort sort, boolean desc, int page, int size) {

        /** Sortable fields for the review-point list. */
        public enum Sort {
            SLUG,
            SORT_ORDER
        }
    }

    /** @param type restrict to one {@link BookingFieldType}; {@code null} ⇒ all. {@code query} matches code + label. */
    record BookingField(String query, Boolean active, BookingFieldType type, Sort sort, boolean desc, int page, int size) {

        /** Sortable fields for the booking-field list. */
        public enum Sort {
            SORT_ORDER,
            CODE
        }
    }
}
