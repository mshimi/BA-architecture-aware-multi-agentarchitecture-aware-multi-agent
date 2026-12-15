package com.example.demo.promocode.internal.queries;

import com.example.demo.supplier.ServiceType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * The admin read model of one promo code — the printable/inspectable shape: the code value, its
 * discount, every restriction, the redemption stats and the resolved attribution names.
 */
public record PromoCodeView(UUID id, String code, int percentage, LocalDate travelFrom, LocalDate travelTill,
        LocalDate bookingFrom, LocalDate bookingTill, ServiceType serviceType, UUID supplierId,
        Integer maxRedemptions, int redeemedCount, UUID partnerId, String partnerName, UUID batchId,
        String note, boolean active, Instant createdAt, Instant deactivatedAt) {
}
