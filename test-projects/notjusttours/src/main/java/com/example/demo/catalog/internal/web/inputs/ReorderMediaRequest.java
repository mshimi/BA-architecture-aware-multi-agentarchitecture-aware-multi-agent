package com.example.demo.catalog.internal.web.inputs;

import jakarta.validation.constraints.Min;

/** Body for changing a media item's priority (its position in the gallery / video order). */
public record ReorderMediaRequest(@Min(value = 0, message = "priority must be >= 0") int priority) {
}
