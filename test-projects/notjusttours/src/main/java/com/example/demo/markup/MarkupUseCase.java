package com.example.demo.markup;

import com.example.demo.supplier.ServiceType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * The {@code markup} module's write-side public API: the commands the admin portal calls. Rows are immutable,
 * so an "edit" is expressed as a create with {@code replaceExisting=true} (deactivate the overlapping active
 * rows at the same scope + insert the new one).
 */
public interface MarkupUseCase {

    /**
     * Author a new active markup row at a scope; returns the new row id. Null scope fields mean "any" on that
     * dimension. {@code validFrom}/{@code validUntil} bound when the rule applies (half-open; null =
     * unbounded), so seasonal margins can be pre-staged. {@link CreateMarkup#replaceExisting()} {@code = false}
     * throws {@link MarkupException.ScopeConflict} when an active row at the scope <em>overlaps the new
     * window</em>; {@code true} deactivates every overlapping row and inserts the new one in one transaction.
     */
    UUID create(CreateMarkup command);

    /** Flip an active row to inactive, recording who and when. A second call throws {@link MarkupException.AlreadyDeactivated}. */
    void deactivate(DeactivateMarkup command);

    /** Create payload. Null scope fields mean "any". {@code serviceId} requires {@code serviceType}. */
    record CreateMarkup(
            ServiceType serviceType,
            UUID serviceId,
            UUID supplierId,
            BigDecimal percentage,
            String note,
            Instant validFrom,
            Instant validUntil,
            UUID adminId,
            boolean replaceExisting) {}

    /** Deactivate payload — targets one markup row, attributed to the acting admin. */
    record DeactivateMarkup(UUID markupId, UUID adminId) {}
}
