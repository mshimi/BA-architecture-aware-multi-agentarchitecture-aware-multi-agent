package com.example.demo.security;

import java.time.Instant;
import java.util.UUID;

/**
 * Published by the {@code security} module when a visitor who carried a guest token signs in or registers —
 * pairing the now-superseded {@code guestId} with the {@code userId} they authenticated as. Part of the
 * module's public API so other modules can react via {@code @ApplicationModuleListener} — notably
 * {@code booking}, which merges the guest's cart into the customer's account.
 *
 * <p>The {@code guestId} is read from a <em>verified</em> guest token (not a client-supplied raw id), so a
 * consumer can trust the pairing.
 */
public record GuestAuthenticated(UUID guestId, UUID userId, Instant occurredAt) {

    public GuestAuthenticated(UUID guestId, UUID userId) {
        this(guestId, userId, Instant.now());
    }
}
