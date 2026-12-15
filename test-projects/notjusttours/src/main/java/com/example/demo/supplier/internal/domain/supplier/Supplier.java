package com.example.demo.supplier.internal.domain.supplier;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.supplier.ServiceType;
import com.example.demo.supplier.SignupFlow;
import com.example.demo.supplier.SupplierEvent;
import com.example.demo.supplier.SupplierException;
import com.example.demo.supplier.SupplierStatus;
import com.example.demo.shared.domain.Slugs;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import org.hibernate.annotations.BatchSize;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for a partner company. Carries identity, a unique slug (derived from the company name),
 * the required {@link CompanyProfile}, optional {@link CompanyDetails}, the admin {@code validated} state,
 * the operational {@link SupplierStatus} lifecycle, the immutable {@link SignupFlow}, the offered
 * {@link ServiceType services} and the per-currency {@link PayoutDetails payout accounts}.
 *
 * <p>{@code validated} and {@code status} are independent: a supplier needs ≥1 service to be validated, and
 * a validated supplier may not drop its last service. Each mutation registers the matching
 * {@link SupplierEvent} (details/logo updates are state-only and emit nothing; profile edits emit
 * {@link SupplierEvent.ProfileUpdated} for consumers that denormalize the company name — F1).
 */
@Entity
@Table(name = "suppliers")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Supplier extends AbstractAggregateRoot<Supplier> {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private String slug;

    @Embedded
    private CompanyProfile profile;

    @Embedded
    private CompanyDetails details;

    private boolean validated;
    private Instant validatedAt;
    private String validatedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SupplierStatus status;

    private String suspensionNote;

    @Enumerated(EnumType.STRING)
    @Column(name = "signup_flow", nullable = false)
    private SignupFlow signupFlow;

    // LAZY + per-finder @EntityGraph (book audit tier 2 #4): the read repository fetch-joins these on the
    // finders that render them (one query per list), while write-side access happens inside the handlers'
    // transactions. @BatchSize stays as the safety net for any stray lazy path (F7's original fix).
    @BatchSize(size = 50)
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "supplier_service", joinColumns = @JoinColumn(name = "supplier_id"))
    @Column(name = "service")
    @Enumerated(EnumType.STRING)
    private Set<ServiceType> services = new LinkedHashSet<>();

    @BatchSize(size = 50)
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "supplier_payout", joinColumns = @JoinColumn(name = "supplier_id"))
    private List<PayoutDetails> payouts = new ArrayList<>();

    private String createdBy;
    private Instant createdAt;
    private Instant updatedAt;

    /**
     * Register a new supplier — not validated, with the slug derived from the company name. An
     * admin-created supplier goes live ({@link SupplierStatus#ACTIVE}); a self-registration starts in
     * {@link SupplierStatus#DRAFT}. Services and payout are added afterwards.
     */
    public static Supplier register(CompanyProfile profile, SignupFlow signupFlow, String createdBy) {
        Objects.requireNonNull(profile, "profile");
        Objects.requireNonNull(signupFlow, "signupFlow");
        String slug = Slugs.from(profile.companyName());
        if (slug.isBlank()) {
            throw new IllegalArgumentException("could not derive a slug from the company name");
        }
        Supplier supplier = new Supplier();
        supplier.id = UUID.randomUUID();
        supplier.slug = slug;
        supplier.profile = profile;
        supplier.details = CompanyDetails.EMPTY;
        supplier.validated = false;
        supplier.status = signupFlow == SignupFlow.ADMIN_CREATED ? SupplierStatus.ACTIVE : SupplierStatus.DRAFT;
        supplier.signupFlow = signupFlow;
        supplier.createdBy = createdBy;
        Instant now = Instant.now();
        supplier.createdAt = now;
        supplier.updatedAt = now;
        supplier.registerEvent(new SupplierEvent.Registered(supplier.id, signupFlow));
        return supplier;
    }

    // ── Validation lifecycle ─────────────────────────────────────────────────────

    /**
     * Admin-validate the supplier; requires at least one assigned service. No-op if already validated —
     * re-validating must not overwrite the original {@code validatedAt}/{@code validatedBy} audit trail (F8).
     */
    public void validate(String by) {
        if (validated) {
            return;
        }
        if (services.isEmpty()) {
            throw new SupplierException.ServiceRequiredForValidation(id);
        }
        this.validated = true;
        this.validatedAt = Instant.now();
        this.validatedBy = by;
        touch();
        registerEvent(new SupplierEvent.Validated(id, by));
    }

    /** Clear validation (no-op if not validated, like every other lifecycle transition — F8). */
    public void invalidate() {
        if (!validated) {
            return;
        }
        this.validated = false;
        this.validatedAt = null;
        this.validatedBy = null;
        touch();
        registerEvent(new SupplierEvent.Invalidated(id));
    }

    // ── Operational lifecycle ────────────────────────────────────────────────────

    /** Switch the supplier on (to active) from draft / suspended / deactivated (no-op if already active). */
    public void activate() {
        if (status != SupplierStatus.ACTIVE) {
            this.status = SupplierStatus.ACTIVE;
            this.suspensionNote = null;
            touch();
            registerEvent(new SupplierEvent.Activated(id));
        }
    }

    /** Put the supplier on hold with a required reason note; re-suspending updates the note. */
    public void suspend(String note) {
        String reason = note == null ? "" : note.trim();
        if (reason.isEmpty()) {
            throw new SupplierException.SuspensionNoteRequired(id);
        }
        this.status = SupplierStatus.SUSPENDED;
        this.suspensionNote = reason;
        touch();
        registerEvent(new SupplierEvent.Suspended(id, reason));
    }

    /** Switch the supplier off (no-op if already deactivated). */
    public void deactivate() {
        if (status != SupplierStatus.DEACTIVATED) {
            this.status = SupplierStatus.DEACTIVATED;
            this.suspensionNote = null;
            touch();
            registerEvent(new SupplierEvent.Deactivated(id));
        }
    }

    // ── Profile / details ────────────────────────────────────────────────────────

    /**
     * Replace the company profile. Emits {@link SupplierEvent.ProfileUpdated} so consumers holding
     * denormalized profile fields (transfers' live {@code supplierName}) can refresh (F1). The slug is
     * deliberately <em>not</em> re-derived on rename — it is public URL identity, and renaming the company
     * must not break existing catalog links.
     */
    public void updateProfile(CompanyProfile profile) {
        this.profile = Objects.requireNonNull(profile, "profile");
        touch();
        registerEvent(new SupplierEvent.ProfileUpdated(id));
    }

    public void updateDetails(CompanyDetails details) {
        this.details = details == null ? CompanyDetails.EMPTY : details;
        touch();
    }

    /** Set (or replace) the logo media reference, keeping the rest of the details (state-only; no event). */
    public void setLogo(UUID logoImageId) {
        this.details = details().withLogoImageId(Objects.requireNonNull(logoImageId, "logoImageId"));
        touch();
    }

    /** Clear the logo media reference (state-only; no event). */
    public void removeLogo() {
        this.details = details().withLogoImageId(null);
        touch();
    }

    // ── Services ─────────────────────────────────────────────────────────────────

    /** Assign a service (no-op + no event if already assigned). */
    public void assignService(ServiceType service) {
        Objects.requireNonNull(service, "service");
        if (services.add(service)) {
            touch();
            registerEvent(new SupplierEvent.ServiceAdded(id, service));
        }
    }

    /** Remove a service; a validated supplier may not drop its last service. */
    public void removeService(ServiceType service) {
        Objects.requireNonNull(service, "service");
        if (validated && services.contains(service) && services.size() == 1) {
            throw new SupplierException.LastServiceCannotBeRemoved(id);
        }
        if (services.remove(service)) {
            touch();
            registerEvent(new SupplierEvent.ServiceRemoved(id, service));
        }
    }

    // ── Payout (one account per currency) ────────────────────────────────────────

    /** Assign (or replace, by currency) a payout account. */
    public void assignPayout(PayoutDetails payout) {
        Objects.requireNonNull(payout, "payout");
        payouts.removeIf(p -> p.currency() == payout.currency());
        payouts.add(payout);
        touch();
        registerEvent(new SupplierEvent.PayoutAssigned(id, payout.currency().code()));
    }

    /** Remove the payout account for a currency (no-op + no event if none). */
    public void removePayout(Currency currency) {
        Objects.requireNonNull(currency, "currency");
        if (payouts.removeIf(p -> p.currency() == currency)) {
            touch();
            registerEvent(new SupplierEvent.PayoutUnassigned(id, currency.code()));
        }
    }

    // ── Accessors ────────────────────────────────────────────────────────────────

    public UUID id() {
        return id;
    }

    public String slug() {
        return slug;
    }

    public CompanyProfile profile() {
        return profile;
    }

    public CompanyDetails details() {
        return details == null ? CompanyDetails.EMPTY : details;
    }

    public boolean isValidated() {
        return validated;
    }

    public Instant validatedAt() {
        return validatedAt;
    }

    public String validatedBy() {
        return validatedBy;
    }

    public SupplierStatus status() {
        return status;
    }

    public String suspensionNote() {
        return suspensionNote;
    }

    public boolean isActive() {
        return status == SupplierStatus.ACTIVE;
    }

    public SignupFlow signupFlow() {
        return signupFlow;
    }

    public Set<ServiceType> services() {
        return Set.copyOf(services);
    }

    public List<PayoutDetails> payouts() {
        return List.copyOf(payouts);
    }

    public String createdBy() {
        return createdBy;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    private void touch() {
        this.updatedAt = Instant.now();
    }
}
