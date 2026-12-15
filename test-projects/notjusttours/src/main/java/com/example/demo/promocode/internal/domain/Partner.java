package com.example.demo.promocode.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Someone promo codes are attributed to — the one entity behind two admin-facing concepts:
 * an {@link PartnerType#AGENCY_WORKER agency worker} (belongs to a {@link TravelAgency} and hands the
 * agency's printed code lists to clients) or a {@link PartnerType#STREET_PROMOTER street promoter}
 * (an individual marketing on the street). Unifying them gives a promo code a single attribution FK
 * ({@code partner_id}) instead of two nullable ones with an XOR invariant; the factories enforce that a
 * worker has an {@code agencyId} and a promoter does not, so the distinction cannot decay.
 */
@Entity
@Table(name = "promo_partners", indexes = @Index(name = "idx_promo_partners_agency", columnList = "agency_id"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Partner {

    /** The two attribution flavors — which admin surface a partner belongs to. */
    public enum PartnerType {
        AGENCY_WORKER,
        STREET_PROMOTER
    }

    @Id
    @Column(name = "id")
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    private PartnerType type;

    /** The owning agency — set iff {@code type == AGENCY_WORKER} (factory-enforced). */
    @Column(name = "agency_id")
    private UUID agencyId;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "phone")
    private String phone;

    @Column(name = "note")
    private String note;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "created_by_admin_id", nullable = false)
    private UUID createdByAdminId;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    @Column(name = "deactivated_by_admin_id")
    private UUID deactivatedByAdminId;

    private Partner(UUID id, PartnerType type, UUID agencyId, String name, String phone, String note,
            UUID createdByAdminId) {
        this.id = id;
        this.type = type;
        this.agencyId = agencyId;
        this.name = name;
        this.phone = phone;
        this.note = note;
        this.active = true;
        this.createdAt = Instant.now();
        this.createdByAdminId = createdByAdminId;
    }

    /** A new active worker of {@code agencyId}. The agency must exist and be active (checked by the handler). */
    public static Partner worker(UUID agencyId, String name, String phone, String note, UUID createdByAdminId) {
        if (agencyId == null) {
            throw new IllegalArgumentException("a worker requires an agencyId");
        }
        return new Partner(UUID.randomUUID(), PartnerType.AGENCY_WORKER, agencyId, name.trim(),
                blankToNull(phone), blankToNull(note), createdByAdminId);
    }

    /** A new active street promoter — an individual with no agency. */
    public static Partner promoter(String name, String phone, String note, UUID createdByAdminId) {
        return new Partner(UUID.randomUUID(), PartnerType.STREET_PROMOTER, null, name.trim(),
                blankToNull(phone), blankToNull(note), createdByAdminId);
    }

    /** Flip this partner to inactive, recording who and when. Returns {@code false} if already inactive. */
    public boolean deactivate(UUID adminId) {
        if (!active) {
            return false;
        }
        this.active = false;
        this.deactivatedAt = Instant.now();
        this.deactivatedByAdminId = adminId;
        return true;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public UUID id() {
        return id;
    }

    public PartnerType type() {
        return type;
    }

    public UUID agencyId() {
        return agencyId;
    }

    public String name() {
        return name;
    }

    public String phone() {
        return phone;
    }

    public String note() {
        return note;
    }

    public boolean isActive() {
        return active;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant deactivatedAt() {
        return deactivatedAt;
    }
}
