package com.example.demo.finance.internal.application.listener;

import com.example.demo.finance.internal.domain.cost.Cost;
import com.example.demo.finance.internal.domain.cost.CostRepository;
import com.example.demo.fulfilment.FulfilmentEvent;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Drives the cost lifecycle off fulfilment's handover events: a booking closing makes each service's
 * supplier money payable, a booking reopening withdraws it — the machinery revenue deliberately shed,
 * landing where it belongs, because supplier figures ARE only final at closing.
 *
 * <p>{@code @ApplicationModuleListener} — async, its own transaction, retried on failure. Redelivery can
 * bring a closure and a reopening out of order; every move carries the event's own moment and the aggregate
 * drops anything older than its last move. A reopening arriving before its closure finds no costs to void —
 * only a warning; the window where the late closure then mints payable costs for an open booking cannot
 * move money, because starting a payment synchronously blocks the booking in fulfilment and that refuses
 * anything not CLOSED.
 */
@Component
class CostListener {

    private static final Logger log = LoggerFactory.getLogger(CostListener.class);

    private final CostRepository costs;

    CostListener(CostRepository costs) {
        this.costs = costs;
    }

    @ApplicationModuleListener
    void on(FulfilmentEvent.BookingClosed event) {
        for (FulfilmentEvent.CostLine line : event.costs()) {
            costs.findByServiceId(line.serviceId()).ifPresentOrElse(cost -> {
                cost.reinstate(line.supplierId(), line.cost(), event.closedAt());
                costs.save(cost);
            }, () -> costs.save(Cost.payable(event.reference(), line.serviceId(), line.supplierId(),
                    line.cost(), event.closedAt())));
        }
        log.info("Costs payable for {} — {} service(s)", event.reference(), event.costs().size());
    }

    @ApplicationModuleListener
    void on(FulfilmentEvent.BookingReopened event) {
        List<Cost> ofBooking = costs.findByBookingReference(event.reference());
        if (ofBooking.isEmpty()) {
            log.warn("Reopening of {} found no costs to void (closure not processed yet, or pre-cost era)",
                    event.reference());
            return;
        }
        for (Cost cost : ofBooking) {
            cost.voided(event.at());
            costs.save(cost);
        }
    }
}
