package com.example.demo.catalog.internal.web.inputs;

import jakarta.validation.Valid;
import java.util.List;

/** Body for wholesale-replacing the excursion's children policies (empty / null clears them). */
public record SetChildrenPoliciesRequest(@Valid List<ChildrenPolicy> policies) {
}
