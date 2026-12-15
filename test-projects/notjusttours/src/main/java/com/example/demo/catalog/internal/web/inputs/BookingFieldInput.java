package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.catalog.internal.domain.excursion.classification.ExcursionRefAssignments.BookingFieldAssignment.Scope;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** A booking field assigned to the excursion: which field, whether it is required, and its scope. */
public class BookingFieldInput {

    @NotNull(message = "bookingField.bookingFieldId is required")
    public UUID bookingFieldId;

    /** Whether the field must be filled when booking (defaults to false). */
    public boolean required;

    @NotNull(message = "bookingField.scope is required")
    public Scope scope;
}