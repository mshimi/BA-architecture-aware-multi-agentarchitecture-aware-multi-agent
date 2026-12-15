package com.example.demo.cart.internal.external;

import com.example.demo.markup.MarkupProvider;
import com.example.demo.supplier.ServiceType;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code markup} module — the single place the booking module resolves the platform
 * markup applied to a supplier NET price. Wraps {@link MarkupProvider}, confines the {@code supplier.ServiceType} enum,
 * and maps to the booking-owned {@link MarkupInfo}.
 */
@Component("cartMarkupGateway")
public class MarkupGateway {

    private final MarkupProvider markup;

    MarkupGateway(MarkupProvider markup) {
        this.markup = markup;
    }

    /** The markup (percentage + resolved rule id) for a supplier's excursion. */
    public MarkupInfo forExcursion(UUID excursionId, UUID supplierId) {
        MarkupProvider.MarkupResult result = markup.resolve(
                new MarkupProvider.MarkupRequest(ServiceType.EXCURSIONS, excursionId, supplierId));
        return new MarkupInfo(result.percentage(), result.markupId());
    }

    /** The markup (percentage + resolved rule id) for a supplier's transfer (supplier-scoped; no per-service id). */
    public MarkupInfo forTransfer(UUID supplierId) {
        MarkupProvider.MarkupResult result = markup.resolve(
                new MarkupProvider.MarkupRequest(ServiceType.TRANSFERS, null, supplierId));
        return new MarkupInfo(result.percentage(), result.markupId());
    }

    /** The booking module's own view of a resolved markup: the {@code percentage} and the rule {@code markupId}. */
    public record MarkupInfo(BigDecimal percentage, UUID markupId) {
    }
}
