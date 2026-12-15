package com.example.demo.pushnotification.domain;

/**
 * {@link NotificationType#GENERAL} detail — a free-text {@code title} and {@code message} for a notification that does
 * not fit a more specific kind (the fallback payload).
 */
public record GeneralPayload(String title, String message) implements Payload {
}
