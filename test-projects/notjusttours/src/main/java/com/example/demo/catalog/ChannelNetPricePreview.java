package com.example.demo.catalog;

import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Money;
import java.time.*;
import java.util.*;

/** Read-only NET quotation for trusted channel administration, including unpublished source excursions.
 * Publication is bypassed only for this preview; departure, party, release, stop-sale and capacity rules still run.
 * No offer discount or storefront markup is applied. This contract neither reserves nor promises availability.
 */
public interface ChannelNetPricePreview {
    Result<Quote, Failure> preview(Request request);
    /** An optional authored pickup unit replaces the selected area's NET unit, retaining catalog child discounts. */
    record Request(UUID excursionId, LocalDate date, LocalTime time, int adults, List<Integer> childAges,
                   UUID pickupAreaId, Money pickupUnitOverride) {}
    /** Unit costs are before offers; a private excursion has one whole-party line, never an invented per-person split. */
    record Quote(UUID excursionId, String zoneId, boolean onRequest, UUID scheduleId, UUID priceRuleId,
                 Money excursionNet, Money transferNet, List<Unit> units) {
        public Quote { units=List.copyOf(units); }
    }
    record Unit(String label, int quantity, Money excursionNet, Money transferNet) {}
    record Failure(String code, String message) {}
}
