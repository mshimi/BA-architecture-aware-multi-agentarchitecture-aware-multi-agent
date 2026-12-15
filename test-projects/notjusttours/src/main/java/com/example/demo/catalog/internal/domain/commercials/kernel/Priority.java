package com.example.demo.catalog.internal.domain.commercials.kernel;

import jakarta.persistence.Embeddable;

/**
 * Orders competing commercial entities: at quote time, among the candidates whose windows match, the one with
 * the highest priority wins the tiebreak. A value object — a non-positive input defaults to {@link #DEFAULT},
 * so a {@code Priority} is always {@code >= 1}. Shared by the commercials entity packages (pricing / offer /
 * schedule / stop-sale); embedded on the entity (its {@code value} column declared via {@code @AttributeOverride}).
 */
@Embeddable
public record Priority(int value) {

    /** The priority an entity gets when none (or a non-positive one) is given. */
    public static final int DEFAULT = 100;

    /** Build a priority, defaulting a non-positive value to {@link #DEFAULT}. */
    public static Priority of(int value) {
        return new Priority(value <= 0 ? DEFAULT : value);
    }

    /** Whether this priority outranks the other. */
    public boolean isHigherThan(Priority other) {
        return value > other.value;
    }
}
