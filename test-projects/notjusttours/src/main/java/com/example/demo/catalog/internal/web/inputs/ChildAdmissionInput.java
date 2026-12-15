package com.example.demo.catalog.internal.web.inputs;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Whether children may join an excursion and the minimum participation age (both required). */
public class ChildAdmissionInput {

    @NotNull(message = "childAdmission.childrenAllowed is required")
    public Boolean childrenAllowed;

    @NotNull(message = "childAdmission.minAge is required")
    @Min(value = 0, message = "childAdmission.minAge must be >= 0")
    public Integer minAge;
}