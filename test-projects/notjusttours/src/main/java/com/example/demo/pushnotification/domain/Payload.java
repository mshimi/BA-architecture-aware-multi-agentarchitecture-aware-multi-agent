package com.example.demo.pushnotification.domain;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/**
 * The type-specific detail carried by a {@link CustomerNotification}, persisted as a JSON document on the aggregate
 * ({@code @JdbcTypeCode(SqlTypes.JSON)}, serialized by the app-wide Jackson format mapper). Sealed and
 * <strong>polymorphic</strong> — one concrete {@code record} per {@link NotificationType} with the fields that kind
 * needs — mirroring the codebase's {@code Breakdown}: Jackson tags the stored JSON with a {@code kind} discriminator
 * so the right record is restored on read. Cross-module references (a booking reference, a ticket id) are plain
 * strings / ids, so this module stays decoupled from {@code booking} / {@code support}.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
@JsonSubTypes({
    @JsonSubTypes.Type(value = SupportReplyPayload.class, name = "SUPPORT_REPLY"),
    @JsonSubTypes.Type(value = SupportClosedPayload.class, name = "SUPPORT_CLOSED"),
    @JsonSubTypes.Type(value = PickupInfoPayload.class, name = "PICKUP_INFO"),
    @JsonSubTypes.Type(value = BookingUpdatePayload.class, name = "BOOKING_UPDATE"),
    @JsonSubTypes.Type(value = PromotionPayload.class, name = "PROMOTION"),
    @JsonSubTypes.Type(value = GeneralPayload.class, name = "GENERAL")
})
public sealed interface Payload permits SupportReplyPayload, SupportClosedPayload, PickupInfoPayload,
        BookingUpdatePayload, PromotionPayload, GeneralPayload {
}
