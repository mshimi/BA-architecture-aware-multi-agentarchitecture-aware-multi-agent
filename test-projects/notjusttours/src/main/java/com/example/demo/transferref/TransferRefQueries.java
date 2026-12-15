package com.example.demo.transferref;

import com.example.demo.geography.LocationType;
import com.example.demo.shared.Page;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The single read API for the {@code transferref} module (one queries reader per module). Admin reads see every
 * vehicle (full {@link VehicleView.Admin}); supplier reads see only active ones (trimmed
 * {@link VehicleView.Supplier}). Search criteria are the nested records of {@link TransferRefSearch}. An
 * implementation lives under {@code internal/queries}.
 */
public interface TransferRefQueries {

    /** Admin list: filter (active + category + text over make/model), sort, paginate. */
    Page<VehicleView.Admin> searchVehicles(TransferRefSearch.Vehicle criteria);

    /** Supplier list: <strong>active</strong> vehicles only, otherwise the same filter/sort/paginate. */
    Page<VehicleView.Supplier> searchActiveVehicles(TransferRefSearch.Vehicle criteria);

    /** Full admin detail by id. */
    Optional<VehicleView.Admin> vehicle(UUID id);

    /** Supplier detail by id — present only when the vehicle is active. */
    Optional<VehicleView.Supplier> activeVehicle(UUID id);

    /** Admin list of transfer extras: filter (active + text over title/description), sort, paginate. */
    Page<TransferExtraView> searchExtras(TransferRefSearch.TransferExtra criteria);

    /** Full transfer-extra detail by id (admin). */
    Optional<TransferExtraView> extra(UUID id);

    /**
     * Every <strong>active</strong> extra, ordered by the one thing a traveller can compare them on — how much
     * room they take ({@code paxValue}), heaviest first, then by id for a stable order.
     *
     * <p>This is what the storefront search form offers. Note what an extra is here and is not: it has a size
     * and a pax-weight, and <em>no price</em>. Selecting one does not add a charge — it enlarges the vehicle
     * the journey needs, so it can change which options come back and what they cost. Any surface that
     * presents extras as priced add-ons is inventing the price.
     */
    List<TransferExtraView> activeExtras();

    /** Admin list of transfer review points: filter (active + text over slug/label), sort, paginate. */
    Page<TransferReviewPointView.Detail> searchTransferReviewPoints(TransferRefSearch.TransferReviewPoint criteria);

    /** Full transfer-review-point detail by id (admin). */
    Optional<TransferReviewPointView.Detail> transferReviewPoint(UUID id);

    /** Every <strong>active</strong> review point, sort order then slug. */
    List<TransferReviewPointView.Summary> activeTransferReviewPoints();

    /**
     * The active review points that apply to one transfer leg running {@code start → target}: those with an
     * exact rule for that direction plus the general ones, sort order then slug. This is what the review
     * module asks per leg when it opens a review (a round trip's legs are separate reviews, each resolved on
     * its own route).
     *
     * <p>A {@code null} {@code start} or {@code target} — a leg whose place types were never captured —
     * matches the general points only.
     */
    List<TransferReviewPointView.Summary> transferReviewPointsForRoute(LocationType start, LocationType target);
}
