package com.example.demo.getyourguide.internal.domain.reservation;

/** Channel reservation lifecycle; transitions are deliberately not implemented. */
public enum ReservationState {
    HELD,
    CONSUMED,
    RELEASED,
    EXPIRED
}

