package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.domain.inventory.InventoryDayId;
import java.time.*;
import java.util.UUID;

/**
 * Seat operations for booking orchestration. The caller MUST own a transaction and persist its
 * reservation/booking in that transaction. These operations do not validate prices or sell an option.
 * No direct web endpoint exposes raw seat claims. Real source coordination remains disconnected.
 */
public interface SharedSeatClaimsUseCase {
    /** Idempotently hold a positive number of physical seats against a shared resource bucket. */
    UUID hold(InventoryDayId day,UUID reservationId,LocalTime start,int seats,Instant expiresAt);
    /** Convert a valid hold without subtracting the same seats twice. */
    void confirm(InventoryDayId day,UUID claimId,UUID bookingId);
    /** Release a held or confirmed commitment once, within the booking cancellation transaction. */
    void release(InventoryDayId day,UUID claimId);
    /** Mark expired holds while retaining their identities/history. Reads already exclude elapsed holds. */
    void expire(InventoryDayId day);
}
