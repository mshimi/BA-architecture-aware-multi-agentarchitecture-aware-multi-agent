package com.example.demo.catalog.internal.web.inputs;

import jakarta.validation.constraints.NotNull;
import java.util.Set;
import java.util.UUID;

/** Body for replacing a set of excursionref ids (categories / tags / info-items / review-points). Empty clears it. */
public record IdSetRequest(@NotNull(message = "ids is required") Set<UUID> ids) {
}
