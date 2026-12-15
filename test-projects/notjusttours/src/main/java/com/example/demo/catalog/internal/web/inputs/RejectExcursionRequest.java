package com.example.demo.catalog.internal.web.inputs;

import jakarta.validation.constraints.NotBlank;

/** Body for rejecting a submitted excursion: the note is shown to the supplier and is required. */
public record RejectExcursionRequest(@NotBlank(message = "note is required") String note) {
}
