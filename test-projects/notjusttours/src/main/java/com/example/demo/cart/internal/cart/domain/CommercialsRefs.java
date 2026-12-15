package com.example.demo.cart.internal.cart.domain;
import com.example.demo.cart.internal.shared.AreaTransferSnapshot;
import com.example.demo.cart.CancellationSnapshot;

import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The commercial references resolved when an {@link ExcursionCartItem} was priced. Most are carried as a plain id;
 * the transfer area and cancellation policy additionally carry a booking-local {@code *Snapshot} — a frozen JSON
 * copy owned by the booking module (never the catalog's own type), from which their id column is derived. Schedule,
 * price rule and cancellation are required; offer, transfer area and children policy are optional. An
 * {@link Embeddable} value object whose columns are named by the embedding entity.
 */
@Embeddable
public class CommercialsRefs implements Serializable {

    private UUID scheduleId;

    private UUID priceRuleId;

    private UUID offerId;

    private UUID areaTransferId;

    @JdbcTypeCode(SqlTypes.JSON)
    private AreaTransferSnapshot areaTransferSnapshot;

    private UUID cancellationId;

    @JdbcTypeCode(SqlTypes.JSON)
    private CancellationSnapshot cancellationSnapshot;

    private UUID childrenPolicyId;

    protected CommercialsRefs() {
        // for JPA
    }

    private CommercialsRefs(UUID scheduleId, UUID priceRuleId, UUID offerId,
            AreaTransferSnapshot areaTransferSnapshot, CancellationSnapshot cancellationSnapshot,
            UUID childrenPolicyId) {
        this.scheduleId = Objects.requireNonNull(scheduleId, "scheduleId must not be null");
        this.priceRuleId = Objects.requireNonNull(priceRuleId, "priceRuleId must not be null");
        this.cancellationSnapshot =
                Objects.requireNonNull(cancellationSnapshot, "cancellationSnapshot must not be null");
        this.offerId = offerId;
        this.areaTransferSnapshot = areaTransferSnapshot;
        this.childrenPolicyId = childrenPolicyId;

        // The snapshotted refs derive their id column from the snapshot (null when the optional area is absent).
        this.cancellationId = cancellationSnapshot.id();
        this.areaTransferId = areaTransferSnapshot == null ? null : areaTransferSnapshot.id();
    }

    public static CommercialsRefs of(UUID scheduleId, UUID priceRuleId, UUID offerId,
            AreaTransferSnapshot areaTransferSnapshot, CancellationSnapshot cancellationSnapshot,
            UUID childrenPolicyId) {
        return new CommercialsRefs(scheduleId, priceRuleId, offerId, areaTransferSnapshot, cancellationSnapshot,
                childrenPolicyId);
    }

    public UUID scheduleId() {
        return scheduleId;
    }

    public UUID priceRuleId() {
        return priceRuleId;
    }

    public UUID offerId() {
        return offerId;
    }

    public UUID areaTransferId() {
        return areaTransferId;
    }

    public AreaTransferSnapshot areaTransferSnapshot() {
        return areaTransferSnapshot;
    }

    public UUID cancellationId() {
        return cancellationId;
    }

    public CancellationSnapshot cancellationSnapshot() {
        return cancellationSnapshot;
    }

    public UUID childrenPolicyId() {
        return childrenPolicyId;
    }
}
