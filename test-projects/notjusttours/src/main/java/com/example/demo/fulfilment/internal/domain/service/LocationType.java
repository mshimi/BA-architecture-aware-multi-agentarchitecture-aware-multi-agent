package com.example.demo.fulfilment.internal.domain.service;

/**
 * The kinds of place a customer is picked up from or dropped at. This module's own copy — the domain imports
 * nothing from {@code geography}, and a frozen copy outlives its source. MUST carry every constant the
 * geography enum has: snapshots map the type BY NAME, and a name missing here breaks booking creation.
 */
public enum LocationType {
    HOTEL,
    AIRPORT,
    PORT,
    RESTAURANT,
    APARTMENT,
    GUEST_HOUSE,
    HOSTEL,
    MALL,
    MARINA,
    ATTRACTION
}
