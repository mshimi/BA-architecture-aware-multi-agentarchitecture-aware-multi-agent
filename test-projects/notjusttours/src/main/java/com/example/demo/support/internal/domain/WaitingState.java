package com.example.demo.support.internal.domain;

/** Whose turn it is on an open ticket — a customer post makes it {@code WAITING_ADMIN}, an admin reply {@code WAITING_CLIENT}. */
public enum WaitingState {
    WAITING_ADMIN,
    WAITING_CLIENT
}
