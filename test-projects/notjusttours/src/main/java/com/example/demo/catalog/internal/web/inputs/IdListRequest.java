package com.example.demo.catalog.internal.web.inputs;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/**
 * Body for arranging one of an excursion's assigned-reference collections: the assigned ids in display order — ALL
 * of them, exactly once (a permutation; anything else is 422 {@code InvalidReorder}). Unlike {@link IdSetRequest}
 * the order of the elements is the payload.
 */
public record IdListRequest(@NotNull(message = "ids is required") List<@NotNull UUID> ids) {
}
