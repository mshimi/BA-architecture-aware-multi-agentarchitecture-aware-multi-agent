package com.example.demo.catalog.internal.queries.inputs;

import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.publication.ExcursionStatus;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import java.util.UUID;
import lombok.Builder;

/**
 * Filter for searching excursions on the read side. Every field is optional — a {@code null} means "do not
 * filter on it":
 *
 * <ul>
 *   <li>{@link #supplierId} — only the given supplier's excursions;</li>
 *   <li>{@link #type} — only the given {@link ExcursionType};</li>
 *   <li>{@link #transferRequirement} — only the given {@link TransferRequirement};</li>
 *   <li>{@link #title} — free-text term matched against the excursion title (any translation);</li>
 *   <li>{@link #supplierName} — free-text term matched against the supplier-given excursion name;</li>
 *   <li>{@link #childrenAllowed} — tri-state: {@code true}/{@code false} to filter, {@code null} for either;</li>
 *   <li>{@link #status} — only the given {@link ExcursionStatus}.</li>
 * </ul>
 *
 * <p>{@link #title} and {@link #supplierName} are two separate text filters so each portal can expose only what
 * it allows — the admin searches by both, the supplier portal by {@link #supplierName} only. When both are given
 * they are combined with <strong>OR</strong> (a row matching either is returned), the rest of the criteria with
 * AND. Built with the Lombok {@link Builder} so callers set only the criteria they filter on, by name.
 */
@Builder
public record ExcursionSearch(
        UUID supplierId,
        ExcursionType type,
        TransferRequirement transferRequirement,
        String title,
        String supplierName,
        Boolean childrenAllowed,
        ExcursionStatus status) {
}