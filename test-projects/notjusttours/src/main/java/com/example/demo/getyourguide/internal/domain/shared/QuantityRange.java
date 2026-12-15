package com.example.demo.getyourguide.internal.domain.shared;

/** Quantity bounds; a null maximum represents no configured upper bound. */
public record QuantityRange(
        int minimum,
        Integer maximum) {
}

