package com.example.demo.shared;

import java.util.List;

/**
 * A generic page of results plus the paging metadata an admin table needs. Replaces per-aggregate page
 * records (e.g. {@code CountryPage}); serializes to {@code {items, page, size, total}}.
 *
 * @param items the items on this page
 * @param page  zero-based page index returned
 * @param size  page size used
 * @param total total number of items matching the filter (across all pages)
 * @param <T>   the item type (typically a read-model view)
 */
public record Page<T>(List<T> items, int page, int size, long total) {
}
