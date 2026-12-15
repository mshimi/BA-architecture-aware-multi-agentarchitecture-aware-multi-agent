package com.example.demo.promocode.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * A travel agency the platform partners with for promo-code marketing: its people
 * ({@link Partner#worker(UUID, String, String, String, UUID) workers}) hand printed code lists to their
 * clients, and redemptions are attributed back through the worker to the agency. A small standalone
 * aggregate — workers reference it by plain {@code agencyId} column (the house cross-aggregate style),
 * never a JPA association.
 */
@Entity
@Table(name = "promo_travel_agencies")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TravelAgency {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "contact_person")
    private String contactPerson;

    @Column(name = "phone")
    private String phone;

    @Column(name = "email")
    private String email;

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

    private TravelAgency(UUID id, String name, String contactPerson, String phone, String email, String note,
            UUID createdByAdminId) {
        this.id = id;
        this.name = name;
        this.contactPerson = contactPerson;
        this.phone = phone;
        this.email = email;
        this.note = note;
        this.active = true;
        this.createdAt = Instant.now();
        this.createdByAdminId = createdByAdminId;
    }

    /** Register a new active agency. {@code name} must be non-blank (validated at the web edge). */
    public static TravelAgency create(String name, String contactPerson, String phone, String email, String note,
            UUID createdByAdminId) {
        return new TravelAgency(UUID.randomUUID(), name.trim(), blankToNull(contactPerson), blankToNull(phone),
                blankToNull(email), blankToNull(note), createdByAdminId);
    }

    /** Update the contact fields (name stays required). */
    public void update(String name, String contactPerson, String phone, String email, String note) {
        this.name = name.trim();
        this.contactPerson = blankToNull(contactPerson);
        this.phone = blankToNull(phone);
        this.email = blankToNull(email);
        this.note = blankToNull(note);
    }

    /** Flip this agency to inactive, recording who and when. Returns {@code false} if already inactive. */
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

    public String name() {
        return name;
    }

    public String contactPerson() {
        return contactPerson;
    }

    public String phone() {
        return phone;
    }

    public String email() {
        return email;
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
