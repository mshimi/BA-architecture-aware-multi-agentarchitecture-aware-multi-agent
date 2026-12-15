package com.example.demo.catalog.internal.domain.commercials;

import com.example.demo.catalog.internal.domain.excursion.ChildAdmission;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.PaxRange;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.transfer.AreaTransfer;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.shared.domain.money.Currency;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The narrow, read-only view of an excursion the commercials side needs — implemented by the {@code Excursion}
 * aggregate, so the commercials aggregate depends on this slim interface rather than the full aggregate and can
 * never mutate the excursion.
 *
 * <p>It exposes exactly what pricing needs and nothing else: the identity and supplier, the {@link ExcursionType
 * type} and {@link Currency} that select and denominate a price rule, and the excursion-level policies a full
 * {@link BookingQuote} layers on — the transfer arrangement, the children policies (excursion / transfer) and the
 * cancellation policy. Anything else about an excursion is deliberately out of reach from here.
 */
public interface CommercialExcursion {

    /** The excursion's id — the identity the commercials aggregate is keyed by. */
    UUID id();

    /** The owning supplier's id (the {@code supplier} module's aggregate id) — the markup scope for pricing. */
    UUID supplierId();

    /** The excursion's storefront slug — its public URL key. */
    String slug();

    /** The excursion's pricing/structure type — selects the concrete price-rule kind (per-person vs group brackets). */
    ExcursionType type();

    /** The excursion's single cost currency — the currency every price rule / bracket amount is built in. */
    Currency currency();

    /** Whether the excursion is currently published (publicly live). */
    boolean isPublished();

    /** Whether transfer (hotel pickup) is required / optional / unavailable for this excursion. */
    TransferRequirement transferRequirement();

    /** ON-REQUEST feature: pay at checkout, or only after the supplier confirmed the request. */
    com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode confirmationMode();

    /** The allowed party size ({@code minPax..maxPax}, max open-ended when null) a booking must fit. */
    PaxRange paxRange();

    /** Whether children may join at all, and from which age — the admission gate a quoted party must pass. */
    ChildAdmission childAdmission();

    /** The configured transfer rule for the requested pickup area, if one is assigned. */
    Optional<AreaTransfer> areaTransfer(UUID areaId);

    /** All the excursion's per-area transfer rules (area + pickup window + cost); empty when it offers no transfer. */
    List<AreaTransfer> areaTransfers();

    /** The children policy that prices the excursion itself (usage covers EXCURSION), if any is set. */
    Optional<ChildrenPolicy> excursionChildrenPolicy();

    /** The children policy that prices transfer (usage covers TRANSFER), if any is set. */
    Optional<ChildrenPolicy> transferChildrenPolicy();

    /** The excursion's cancellation policy, if one is set. */
    Optional<CancellationPolicy> cancellationPolicy();

    /**
     * The excursion's distinct children policies — the {@link #excursionChildrenPolicy() excursion} and
     * {@link #transferChildrenPolicy() transfer} policies deduplicated by id (a single policy covering
     * {@code BOTH} roles appears once). Empty when the excursion prices no children.
     */
    default List<ChildrenPolicy> childrenPolicies() {
        List<ChildrenPolicy> policies = new ArrayList<>(2);
        excursionChildrenPolicy().ifPresent(policies::add);
        transferChildrenPolicy()
                .filter(transfer -> policies.stream().noneMatch(p -> p.id().equals(transfer.id())))
                .ifPresent(policies::add);
        return List.copyOf(policies);
    }

    /**
     * The oldest age still priced as a child — the largest band {@code ageTo} across {@link #childrenPolicies()};
     * {@code 0} when the excursion prices no children.
     */
    default int maxChildAge() {
        return childrenPolicies().stream()
                .flatMap(policy -> policy.bands().stream())
                .mapToInt(ChildAgeBand::ageTo)
                .max()
                .orElse(0);
    }
}
