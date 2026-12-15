package com.example.demo.catalog.internal.domain.excursion.transfer;

import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.publication.PublishReadiness;
import com.example.demo.catalog.internal.domain.excursion.publication.PublishReadinessChecker;
import com.example.demo.catalog.internal.domain.excursion.publication.PublishRequirement;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The transfer arrangement for an {@link Excursion}: the overall {@link TransferRequirement} plus the set of
 * per-area transfer offerings ({@link AreaTransfer}) it applies to.
 *
 * <p>Persistence type mappings live here: {@code requirement} is an enum stored as a string, and
 * {@code areaTransfers} is mapped as a single JSON document via {@link SqlTypes#JSON} — {@code jsonb} on
 * PostgreSQL, the portable {@code json} type elsewhere (e.g. H2 in tests). The <em>columns</em> themselves
 * (names, nullability) are declared by the embedding entity via {@code @AttributeOverride}, so this VO stays
 * agnostic about where it is stored.
 *
 * <p>A cohesive transfer concept living on the aggregate. All attributes are private with no accessors until
 * something outside the aggregate needs to read them.
 */
@Embeddable
public class TransferPolicy implements Serializable, PublishReadiness {

    /** Whether transfer is required, optional or unavailable for the excursion. */
    @Enumerated(EnumType.STRING)
    private TransferRequirement requirement;

    /** The configured per-area transfer offerings, mapped as a single JSON(B) document. */
    @JdbcTypeCode(SqlTypes.JSON)
    private Set<AreaTransfer> areaTransfers = new LinkedHashSet<>();

    protected TransferPolicy() {
        // for JPA
    }

    private TransferPolicy(TransferRequirement requirement) {
        this.requirement = Objects.requireNonNull(requirement, "requirement must not be null");
        this.areaTransfers = new LinkedHashSet<>();
    }

    /**
     * Create a transfer policy with the given requirement and no area rules yet. Areas are added afterwards via
     * {@link #assignArea(AreaTransfer)} (one rule per area; none may be added when transfer is
     * {@link TransferRequirement#UNAVAILABLE}).
     */
    public static TransferPolicy of(TransferRequirement requirement) {
        return new TransferPolicy(requirement);
    }

    // ── Editing ──────────────────────────────────────────────────────────────────────────────────

    /**
     * Apply a single {@link TransferEdit} (area rules priced in {@code currency}) and return the resulting
     * {@link TransferChanges} — the newly assigned rules, the ids of rules removed/replaced, and any requirement
     * change — so the aggregate can emit one event per entry. All the transfer mechanics and invariants live
     * here; the aggregate just dispatches and maps the changes to events.
     */
    public TransferChanges apply(TransferEdit edit, Currency currency) {
        return switch (edit) {
            case TransferEdit.AssignArea e -> {
                List<UUID> unassigned = new ArrayList<>();
                AreaTransfer transfer = AreaTransfer.create(e.areaId(), e.pickupWindow(), Money.of(e.amount(), currency));
                assignArea(transfer).ifPresent(unassigned::add);
                yield new TransferChanges(List.of(transfer), unassigned, Optional.empty());
            }
            case TransferEdit.UnassignArea e -> {
                List<UUID> unassigned = new ArrayList<>();
                unassignArea(e.areaId()).ifPresent(unassigned::add);
                yield new TransferChanges(List.of(), unassigned, Optional.empty());
            }
            case TransferEdit.RequireTransfer e -> new TransferChanges(List.of(), List.of(),
                    requireTransfer().map(previous -> new RequirementChange(previous, TransferRequirement.REQUIRED)));
            case TransferEdit.AllowOptionalTransfer e -> new TransferChanges(List.of(), List.of(),
                    allowOptionalTransfer().map(previous -> new RequirementChange(previous, TransferRequirement.OPTIONAL)));
            case TransferEdit.WithdrawTransfer e -> withdraw();
            case TransferEdit.Configure e -> configure(e, currency);
        };
    }

    private TransferChanges withdraw() {
        WithdrawResult result = withdrawTransfer();
        return new TransferChanges(List.of(), new ArrayList<>(result.removedIds()),
                result.previousRequirement().map(previous -> new RequirementChange(previous, TransferRequirement.UNAVAILABLE)));
    }

    private TransferChanges configure(TransferEdit.Configure edit, Currency currency) {
        Objects.requireNonNull(edit.requirement(), "requirement must not be null");
        if (edit.requirement() == TransferRequirement.UNAVAILABLE) {
            if (edit.areas() != null && !edit.areas().isEmpty()) {
                throw new ExcursionException.TransferNotOffered("transfer is UNAVAILABLE; no area rules may be assigned");
            }
            return withdraw();
        }
        List<UUID> unassigned = new ArrayList<>();
        // Clear the current rules first so this is a true wholesale replace.
        for (UUID areaId : areaTransfers.stream().map(AreaTransfer::areaId).toList()) {
            unassignArea(areaId).ifPresent(unassigned::add);
        }
        Optional<RequirementChange> requirementChange = (edit.requirement() == TransferRequirement.REQUIRED
                ? requireTransfer() : allowOptionalTransfer())
                .map(previous -> new RequirementChange(previous, edit.requirement()));
        List<AreaTransfer> assigned = new ArrayList<>();
        if (edit.areas() != null) {
            for (TransferEdit.AssignArea area : edit.areas()) {
                AreaTransfer transfer = AreaTransfer.create(area.areaId(), area.pickupWindow(), Money.of(area.amount(), currency));
                assignArea(transfer).ifPresent(unassigned::add);
                assigned.add(transfer);
            }
        }
        return new TransferChanges(assigned, unassigned, requirementChange);
    }

    // ── Publication readiness ────────────────────────────────────────────────────────────────────────

    /**
     * Report the transfer requirement that is not yet met: when transfer is offered ({@code REQUIRED}/{@code
     * OPTIONAL}) at least one area transfer must be configured. When transfer is {@code UNAVAILABLE} there is
     * nothing to check here.
     */
    @Override
    public void checkReadiness(PublishReadinessChecker checker) {
        if (requirement.requiresTransferArea()) {
            checker.require(!areaTransfers.isEmpty(), PublishRequirement.TRANSFER_AREA);
        }
    }

    /** Whether a guest may book this excursion without transfer — the aggregate's meeting-point rule keys off this. */
    public boolean canBookWithoutTransfer() {
        return requirement.canBookWithoutTransfer();
    }

    // ── Read accessors (the aggregate projects these into the read view) ─────────────────────────────

    public TransferRequirement requirement() {
        return requirement;
    }

    public Set<AreaTransfer> areaTransfers() {
        return areaTransfers;
    }

    /** The configured transfer rule for the given area, if one is assigned. */
    public Optional<AreaTransfer> areaTransferFor(UUID areaId) {
        return areaTransfers.stream().filter(transfer -> transfer.areaId().equals(areaId)).findFirst();
    }


    // ── Area transfer rules ──────────────────────────────────────────────────────────────────────

    /**
     * Assign a per-area transfer rule (only when transfer is offered; one rule per area). If the area already
     * has a rule it is replaced — the old one is removed and the new one added.
     *
     * <p>The newly assigned id is the caller's own {@code transfer.id()}; this returns only the <em>replaced</em>
     * rule's id so the caller can tell the two apart.
     *
     * @return the id of the rule that was replaced, or empty if the area had no rule (a pure add)
     * @throws IllegalStateException if transfer is unavailable for this excursion
     */
    private Optional<UUID> assignArea(AreaTransfer transfer) {
        Objects.requireNonNull(transfer, "transfer must not be null");
        if (!canAddAreaTransfer()) {
            throw new ExcursionException.TransferNotOffered(
                    "Cannot assign an area transfer while transfer is " + requirement);
        }
        Optional<AreaTransfer> replaced = areaTransfers.stream()
                .filter(existing -> existing.areaId().equals(transfer.areaId()))
                .findFirst();
        replaced.ifPresent(areaTransfers::remove);
        areaTransfers.add(transfer);
        return replaced.map(AreaTransfer::id);
    }

    /**
     * Unassign the transfer rule for the given area.
     *
     * @return the id of the removed rule, or empty if the area had no rule
     */
    private Optional<UUID> unassignArea(UUID areaId) {
        Objects.requireNonNull(areaId, "areaId must not be null");
        Optional<AreaTransfer> removed = areaTransfers.stream()
                .filter(transfer -> transfer.areaId().equals(areaId))
                .findFirst();
        removed.ifPresent(areaTransfers::remove);
        return removed.map(AreaTransfer::id);
    }

    // ── Requirement ──────────────────────────────────────────────────────────────────────────────

    /**
     * Make transfer mandatory for booking.
     *
     * @return the previous requirement if it actually changed, or empty if it was already required
     */
    private Optional<TransferRequirement> requireTransfer() {
        return changeRequirement(TransferRequirement.REQUIRED);
    }

    /**
     * Allow transfer to be added or skipped at the guest's choice.
     *
     * @return the previous requirement if it actually changed, or empty if it was already optional
     */
    private Optional<TransferRequirement> allowOptionalTransfer() {
        return changeRequirement(TransferRequirement.OPTIONAL);
    }

    /**
     * Stop offering transfer entirely: clears every area transfer rule and sets the requirement to
     * {@link TransferRequirement#UNAVAILABLE}.
     *
     * @return the previous requirement (if it changed) and the ids of the removed rules — so the aggregate can
     *     emit a requirement-changed event and one unassigned event per rule; both empty if already unavailable
     */
    private WithdrawResult withdrawTransfer() {
        if (requirement == TransferRequirement.UNAVAILABLE) {
            return new WithdrawResult(Optional.empty(), Set.of());
        }
        TransferRequirement previous = requirement;
        Set<UUID> removedIds = areaTransfers.stream()
                .map(AreaTransfer::id)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        areaTransfers.clear();
        this.requirement = TransferRequirement.UNAVAILABLE;
        return new WithdrawResult(Optional.of(previous), Collections.unmodifiableSet(removedIds));
    }

    private Optional<TransferRequirement> changeRequirement(TransferRequirement target) {
        if (requirement == target) {
            return Optional.empty();
        }
        TransferRequirement previous = requirement;
        this.requirement = target;
        return Optional.of(previous);
    }

    private boolean canAddAreaTransfer() {
        return requirement != TransferRequirement.UNAVAILABLE;
    }

    /**
     * Outcome of {@link #withdrawTransfer()}: the previous requirement (present only if it changed) and the
     * ids of the area transfer rules that were removed.
     */
    public record WithdrawResult(Optional<TransferRequirement> previousRequirement, Set<UUID> removedIds) {}

    /**
     * The outcome of {@link #apply}: the area rules newly {@code assigned}, the ids of rules {@code unassigned}
     * (removed or replaced), and any {@code requirementChange}. The aggregate emits one event per entry.
     */
    public record TransferChanges(
            List<AreaTransfer> assigned, List<UUID> unassigned, Optional<RequirementChange> requirementChange) {}

    /** A change of the overall {@link TransferRequirement}, from {@code previous} to {@code next}. */
    public record RequirementChange(TransferRequirement previous, TransferRequirement next) {}
}