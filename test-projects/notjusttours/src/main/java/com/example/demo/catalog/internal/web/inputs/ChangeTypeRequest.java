package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import jakarta.validation.constraints.NotNull;

/** Body for changing the excursion type (SHARED / PRIVATE). */
public record ChangeTypeRequest(@NotNull(message = "type is required") ExcursionType type) {
}
