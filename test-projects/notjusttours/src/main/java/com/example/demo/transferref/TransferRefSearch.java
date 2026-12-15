package com.example.demo.transferref;

/**
 * Admin / supplier list search + filter + paging criteria for the {@code transferref} module, one nested record
 * per aggregate (mirrors {@code ExcursionRefSearch}). The common knobs: a case-insensitive {@code query} matched
 * against make + model ({@code null}/blank ⇒ no text filter), an optional {@code active} tri-state ({@code null}
 * ⇒ both; the supplier list forces it to active), an optional {@link VehicleCategory} filter, a {@code sort}
 * field, a {@code desc} direction, and {@code page}/{@code size} (page clamped to ≥0, size to 1..100 by the reader).
 */
public interface TransferRefSearch {

    record Vehicle(String query, Boolean active, VehicleCategory category, Sort sort, boolean desc, int page, int size) {

        /** Sortable fields for the vehicle list. */
        public enum Sort {
            MAKE,
            MODEL
        }
    }

    /** @param query matches the title + description translations. */
    record TransferExtra(String query, Boolean active, Sort sort, boolean desc, int page, int size) {

        /** Sortable fields for the transfer-extra list. */
        public enum Sort {
            TITLE,
            PAX_VALUE
        }
    }

    /**
     * @param query matches the slug + the label translations.
     *
     * <p>No route filter: resolving the points for a concrete route is
     * {@code TransferRefQueries.transferReviewPointsForRoute(start, target)}, not a list criterion.
     */
    record TransferReviewPoint(String query, Boolean active, Sort sort, boolean desc, int page, int size) {

        /** Sortable fields for the transfer-review-point list. */
        public enum Sort {
            SLUG,
            SORT_ORDER
        }
    }
}
