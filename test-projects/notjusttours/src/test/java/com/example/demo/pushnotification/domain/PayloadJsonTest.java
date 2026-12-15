package com.example.demo.pushnotification.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.shared.infrastructure.SharedJsonMapper;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Proves the polymorphic {@link Payload} hierarchy round-trips through the shared Jackson 3 mapper that persists the
 * {@code payload} jsonb column — the {@code kind} discriminator selects the concrete class, and the plain-class
 * subtypes (de)serialize via their {@code @JsonProperty} annotations (including {@code java.time}).
 */
class PayloadJsonTest {

    @Test
    void supportReplyRoundTripsPolymorphically() {
        UUID ticketId = UUID.randomUUID();
        Payload original = new SupportReplyPayload(ticketId, "Thanks for reaching out");

        String json = SharedJsonMapper.INSTANCE.writeValueAsString(original);
        assertThat(json).contains("\"kind\":\"SUPPORT_REPLY\"").contains(ticketId.toString());

        Payload back = SharedJsonMapper.INSTANCE.readValue(json, Payload.class);
        assertThat(back).isInstanceOf(SupportReplyPayload.class);
        assertThat(((SupportReplyPayload) back).ticketId()).isEqualTo(ticketId);
        assertThat(((SupportReplyPayload) back).excerpt()).isEqualTo("Thanks for reaching out");
    }

    @Test
    void pickupInfoRoundTripsWithTimestamp() {
        LocalDateTime pickupAt = LocalDateTime.of(2026, 8, 15, 6, 30);
        Payload original = new PickupInfoPayload("NJT-123", pickupAt, "Hotel lobby");

        String json = SharedJsonMapper.INSTANCE.writeValueAsString(original);
        assertThat(json).contains("\"kind\":\"PICKUP_INFO\"");

        Payload back = SharedJsonMapper.INSTANCE.readValue(json, Payload.class);
        assertThat(back).isInstanceOf(PickupInfoPayload.class);
        PickupInfoPayload p = (PickupInfoPayload) back;
        assertThat(p.bookingReference()).isEqualTo("NJT-123");
        assertThat(p.pickupAt()).isEqualTo(pickupAt);
        assertThat(p.pickupPoint()).isEqualTo("Hotel lobby");
    }

    @Test
    void everyKindKeepsItsConcreteTypeThroughTheBaseType() {
        Payload[] all = {
            new SupportReplyPayload(UUID.randomUUID(), "hi"),
            new PickupInfoPayload("NJT-1", LocalDateTime.now().withNano(0), "Lobby"),
            new BookingUpdatePayload("NJT-2", "confirmed"),
            new PromotionPayload("Summer sale", "SUN10"),
            new GeneralPayload("Heads up", "Something happened"),
        };
        for (Payload payload : all) {
            String json = SharedJsonMapper.INSTANCE.writeValueAsString(payload);
            Payload back = SharedJsonMapper.INSTANCE.readValue(json, Payload.class);
            assertThat(back).isInstanceOf(payload.getClass());
        }
    }
}
