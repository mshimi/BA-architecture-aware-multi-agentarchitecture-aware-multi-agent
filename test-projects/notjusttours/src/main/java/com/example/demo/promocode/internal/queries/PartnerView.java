package com.example.demo.promocode.internal.queries;

import com.example.demo.promocode.internal.domain.Partner;
import java.time.Instant;
import java.util.UUID;

/**
 * The admin read model of a partner (agency worker or street promoter); {@code agencyId}/{@code agencyName}
 * are null for promoters.
 */
public record PartnerView(UUID id, Partner.PartnerType type, UUID agencyId, String agencyName, String name,
        String phone, String note, boolean active, Instant createdAt, Instant deactivatedAt) {
}
