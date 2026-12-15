package com.example.demo.supplier;

/**
 * Search / filter / paging criteria for the admin supplier list.
 *
 * @param query     case-insensitive substring matched against company name, slug and reservation email;
 *                  {@code null}/blank ⇒ no text filter
 * @param status    keep only suppliers in this {@link SupplierStatus}; {@code null} ⇒ all
 * @param validated keep only suppliers with this validation state; {@code null} ⇒ both
 * @param service   keep only suppliers offering this {@link ServiceType}; {@code null} ⇒ all
 * @param sort      sort field (defaults to {@link Sort#COMPANY_NAME} when {@code null})
 * @param desc      descending when {@code true}
 * @param page      zero-based page index (negatives clamped to 0)
 * @param size      page size (clamped to 1..100; default applied by the reader)
 */
public record SupplierSearch(
        String query,
        SupplierStatus status,
        Boolean validated,
        ServiceType service,
        Sort sort,
        boolean desc,
        int page,
        int size) {

    /** Sortable fields for the supplier list. */
    public enum Sort {
        COMPANY_NAME,
        CREATED_AT
    }
}
