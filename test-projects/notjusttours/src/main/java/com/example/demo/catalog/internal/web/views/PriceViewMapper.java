package com.example.demo.catalog.internal.web.views;

import com.example.demo.catalog.internal.domain.commercials.pricing.GroupBracket;
import com.example.demo.catalog.internal.queries.views.PriceRow;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.money.Currency;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Assembles {@link PriceView}s from a catalog {@link PriceRow}. Like {@link ScheduleViewMapper} there is no
 * cross-module enrichment, but the pricing is flattened: the per-person {@code Money} → {@code pricePerPerson}
 * (amount) + {@code currency}, and each domain {@link GroupBracket} → a {@code PriceView.GroupBracket} (its base +
 * per-head amounts). A rule fills either the per-person price or the brackets, so only the applicable side is set.
 */
@Component
public class PriceViewMapper {

    /** A page of price views from the queries-layer rows (Spring page → the shared {@code {items,page,size,total}}). */
    public Page<PriceView> toPage(org.springframework.data.domain.Page<PriceRow> rows) {
        return new Page<>(
                rows.getContent().stream().map(PriceViewMapper::toView).toList(),
                rows.getNumber(), rows.getSize(), rows.getTotalElements());
    }

    /** A single price view from its row (per-person Money / brackets flattened; {@code active} = its status is ACTIVE). */
    public static PriceView toView(PriceRow row) {
        return PriceView.builder()
                .id(row.id())
                .excursionId(row.excursionId())
                .departureFrom(row.departureFrom())
                .departureTill(row.departureTill())
                .bookingFrom(row.bookingFrom())
                .bookingTill(row.bookingTill())
                .startTimes(row.startTimes())
                .priority(row.priority())
                .status(row.status())
                .active(row.status() == null ? null : row.status().isActive())
                .currency(currencyOf(row))
                .pricePerPerson(row.pricePerPerson() == null ? null : row.pricePerPerson().amount())
                .brackets(toBrackets(row.brackets()))
                .createdAt(row.createdAt())
                .deactivatedAt(row.deactivatedAt())
                .createdBy(row.createdBy())
                // the only post-create write is the retire, so updated_by IS the retiring admin
                .retiredBy(row.deactivatedAt() != null ? row.updatedBy() : null)
                .build();
    }

    /** The rule's currency: from the per-person price (Shared) or the first bracket's flat price (Private). */
    private static Currency currencyOf(PriceRow row) {
        if (row.pricePerPerson() != null) {
            return row.pricePerPerson().currency();
        }
        List<GroupBracket> brackets = row.brackets();
        return brackets == null || brackets.isEmpty() ? null : brackets.get(0).basePrice().currency();
    }

    private static List<PriceView.GroupBracket> toBrackets(List<GroupBracket> brackets) {
        if (brackets == null || brackets.isEmpty()) {
            return null; // @JsonInclude(NON_NULL) omits it for a per-person rule
        }
        return brackets.stream()
                .map(b -> new PriceView.GroupBracket(b.paxFrom(), b.paxTo(), b.basePrice().amount(),
                        b.pricePerPerson() == null ? null : b.pricePerPerson().amount(), b.sortOrder()))
                .toList();
    }
}