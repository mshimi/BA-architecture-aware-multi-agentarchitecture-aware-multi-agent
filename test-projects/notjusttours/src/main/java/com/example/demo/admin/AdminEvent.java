package com.example.demo.admin;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain events of the {@code admin} module — the facts about who administers the platform, for whoever cares
 * (an audit trail, a notification). Ids only, on purpose: the durable {@code event_publication} row is narrow, and
 * a consumer that needs the names or the permission set reads them fresh from the module.
 *
 * <p>Sealed so consumers can exhaustively {@code switch}. Registered on the {@code Admin} aggregate and published
 * when it is saved.
 */
public sealed interface AdminEvent {

    /** The administrator concerned — the iam user id, which is also the admin id. */
    UUID adminId();

    /** Who did it — {@code null} when the platform itself did (a seeded, backfilled or event-provisioned admin). */
    UUID byAdminId();

    Instant occurredAt();

    /** An administrator came into being (invited, promoted, seeded, or backfilled), or a revoked one was re-instated. */
    record AdminProvisioned(UUID adminId, UUID byAdminId, Instant occurredAt) implements AdminEvent {
    }

    /** An administrator's set of permissions was replaced. */
    record AdminPermissionsChanged(UUID adminId, UUID byAdminId, Instant occurredAt) implements AdminEvent {
    }

    /** An administrator's access was taken away (their account lives on, as a customer). */
    record AdminRevoked(UUID adminId, UUID byAdminId, Instant occurredAt) implements AdminEvent {
    }
}
