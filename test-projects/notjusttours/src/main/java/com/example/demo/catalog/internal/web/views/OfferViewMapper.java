package com.example.demo.catalog.internal.web.views;

import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.catalog.internal.domain.commercials.offer.OfferState;
import com.example.demo.catalog.internal.queries.views.OfferRow;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

/**
 * Assembles {@link OfferView}s from a catalog {@link OfferRow}. Like {@link ScheduleViewMapper} /
 * {@link PriceViewMapper} there is no cross-module enrichment, but two things are derived: the per-kind discount
 * value is projected onto only the fields that apply ({@code percent} for PERCENTAGE_DISCOUNT / EARLY_BOOKING,
 * {@code amount}+{@code currency} for FIXED_PRICE / MINUS_PRICE, {@code daysBefore} for EARLY_BOOKING), and the
 * display {@link OfferState} is computed from the booking window vs today (mirroring {@code Offer.state}) — the row
 * carries only the persisted {@code disabled} flag.
 */
@Component
public class OfferViewMapper {

    private final java.time.Clock clock;

    OfferViewMapper(java.time.Clock clock) {
        this.clock = clock;
    }

    /** A page of offer views from the queries-layer rows (Spring page → the shared {@code {items,page,size,total}}). */
    public Page<OfferView> toPage(org.springframework.data.domain.Page<OfferRow> rows) {
        return new Page<>(
                rows.getContent().stream().map(this::toView).toList(),
                rows.getNumber(), rows.getSize(), rows.getTotalElements());
    }

    /** A single offer view from its row (per-kind discount projected; {@code state} derived as of today). */
    public OfferView toView(OfferRow row) {
        OfferKind kind = row.kind();
        return OfferView.builder()
                .id(row.id())
                .excursionId(row.excursionId())
                .kind(kind)
                .percent(hasPercent(kind) ? row.percent() : null)
                .amount(row.amount() == null ? null : row.amount().amount())
                .currency(row.amount() == null ? null : row.amount().currency())
                .daysBefore(kind == OfferKind.EARLY_BOOKING ? row.daysBefore() : null)
                .departureFrom(row.departureFrom())
                .departureTill(row.departureTill())
                .bookingFrom(row.bookingFrom())
                .bookingTill(row.bookingTill())
                .startTimes(row.startTimes())
                .priority(row.priority())
                .disabled(row.disabled())
                .state(deriveState(row))
                .createdAt(row.createdAt())
                .createdBy(row.createdBy())
                // On immutable rows the last writer is whoever withdrew it — meaningful only once disabled.
                .retiredBy(row.disabled() ? row.updatedBy() : null)
                .build();
    }

    /** The kinds carrying a percentage-off value (the others carry a money amount). */
    private static boolean hasPercent(OfferKind kind) {
        return kind == OfferKind.PERCENTAGE_DISCOUNT || kind == OfferKind.EARLY_BOOKING;
    }

    /** Display state as of today, mirroring {@code Offer.state}: DISABLED if withdrawn, else SCHEDULED / ACTIVE / EXPIRED. */
    private OfferState deriveState(OfferRow row) {
        if (row.disabled()) {
            return OfferState.DISABLED;
        }
        LocalDate today = BusinessTime.today(clock);
        if (row.bookingFrom() != null && today.isBefore(row.bookingFrom())) {
            return OfferState.SCHEDULED;
        }
        if (row.bookingTill() != null && today.isAfter(row.bookingTill())) {
            return OfferState.EXPIRED;
        }
        return OfferState.ACTIVE;
    }
}