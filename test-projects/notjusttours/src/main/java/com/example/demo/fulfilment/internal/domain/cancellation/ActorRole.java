package com.example.demo.fulfilment.internal.domain.cancellation;

/**
 * In what capacity somebody acted on a booking — who cancelled, who created a replacement.
 */
public enum ActorRole {
    CUSTOMER,
    ADMIN,
    SUPPLIER,
    SYSTEM
}
