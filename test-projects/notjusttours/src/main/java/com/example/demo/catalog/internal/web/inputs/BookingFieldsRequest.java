package com.example.demo.catalog.internal.web.inputs;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Body for replacing the excursion's booking-field assignments (sort order is the list position). */
public record BookingFieldsRequest(
        @NotNull(message = "bookingFields is required") @Valid List<BookingFieldInput> bookingFields) {
}
