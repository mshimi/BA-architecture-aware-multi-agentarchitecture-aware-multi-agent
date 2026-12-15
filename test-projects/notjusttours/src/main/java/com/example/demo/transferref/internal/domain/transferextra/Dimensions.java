package com.example.demo.transferref.internal.domain.transferextra;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The physical size of a {@link TransferExtra} — its {@code length}, {@code width} and {@code height} — bundled
 * into one embeddable value object. Built via {@link #of(double, double, double)} (each dimension must be
 * non-negative). No getters (the read side projects the columns directly).
 */
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Dimensions {

    @Column(name = "size_length", nullable = false)
    private double length;

    @Column(name = "size_width", nullable = false)
    private double width;

    @Column(name = "size_height", nullable = false)
    private double height;

    public static Dimensions of(double length, double width, double height) {
        Dimensions dimensions = new Dimensions();
        dimensions.length = requireNonNegative(length, "length");
        dimensions.width = requireNonNegative(width, "width");
        dimensions.height = requireNonNegative(height, "height");
        return dimensions;
    }

    private static double requireNonNegative(double value, String field) {
        if (value < 0) {
            throw new IllegalArgumentException(field + " must not be negative");
        }
        return value;
    }
}
