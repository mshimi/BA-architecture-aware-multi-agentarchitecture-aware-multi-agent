package com.example.demo.getyourguide.internal.domain.booking;

/** Traveler details supplied for channel booking operations. */
public record Traveler(
        String firstName,
        String lastName,
        String email,
        String phoneNumber) {
}

