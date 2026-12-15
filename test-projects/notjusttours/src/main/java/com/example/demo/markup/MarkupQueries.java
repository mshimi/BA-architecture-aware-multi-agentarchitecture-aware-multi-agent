package com.example.demo.markup;

import com.example.demo.shared.Page;
import java.util.Optional;
import java.util.UUID;

/**
 * The {@code markup} module's read-side public API for the admin portal: the paged, filterable markup list
 * (active set or full audit history — see {@link MarkupSearch}) and single-row lookup. Views come back with
 * display names enriched (supplier, acting admins). Implemented by an internal query handler.
 */
public interface MarkupQueries {

    /** The markup rows matching {@code criteria} — active set (most-specific first) or history (newest first). */
    Page<MarkupView> search(MarkupSearch criteria);

    /** One markup row (any state), enriched like {@link #search}; empty when no row has that id. */
    Optional<MarkupView> byId(UUID id);
}
