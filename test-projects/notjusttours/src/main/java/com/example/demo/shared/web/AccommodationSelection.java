package com.example.demo.shared.web;

import java.util.UUID;

/**
 * The visitor's selected accommodation, decoded from the {@code ACC} cookie — a {@link Type} (a hotel, i.e. a
 * geography {@code Location} of type {@code HOTEL}, or a {@code City}) and the {@link #id} of that location or city.
 * Injected into a controller parameter with {@link Accommodation @Accommodation}.
 */
public record AccommodationSelection(Type type, UUID id) {

    /** What the selected accommodation refers to. */
    public enum Type {
        /** A hotel — a geography {@code Location} of type {@code HOTEL} (cookie prefix {@code H}). */
        HOTEL,
        /** A city — a geography {@code City} (cookie prefix {@code C}). */
        CITY
    }

    /** Whether the selection is a hotel. */
    public boolean isHotel() {
        return type == Type.HOTEL;
    }

    /** Whether the selection is a city. */
    public boolean isCity() {
        return type == Type.CITY;
    }
}
