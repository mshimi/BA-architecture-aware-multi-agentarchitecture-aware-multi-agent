package com.example.demo.admin.internal.application.auditlog;

import com.example.demo.admin.internal.domain.auditlog.AuditAction;
import com.example.demo.fulfilment.FulfilmentEvent;
import com.example.demo.fulfilment.RideEvent;
import com.example.demo.fulfilment.TripEvent;
import com.example.demo.shared.domain.money.Money;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Fulfilment's freeze/restate/cancel acts. {@code BookingBlocked} and {@code MoneyAdjusted} have named the
 * audit log as their consumer in their own javadoc since they were written — this class is that consumer.
 * Cancellations are recorded only when an ADMIN did them ({@code byRole}); a customer cancelling their own
 * trip, a supplier standing down, or the system expiring something is lifecycle, not privilege. Likewise
 * {@code CustomerOwedMoney} only when {@code by} names a person — system-computed debts are credit's record.
 */
@Component
class FulfilmentAuditListener {

    private static final String BOOKING = "BOOKING";

    private final RecordAuditEntryUseCase record;

    FulfilmentAuditListener(RecordAuditEntryUseCase record) {
        this.record = record;
    }

    @ApplicationModuleListener
    void on(FulfilmentEvent.BookingBlocked event) {
        record.execute(AuditAction.BOOKING_BLOCKED, event.by(), BOOKING, event.reference(), Map.of(),
                event.at());
    }

    @ApplicationModuleListener
    void on(FulfilmentEvent.BookingReopened event) {
        record.execute(AuditAction.BOOKING_REOPENED, event.by(), BOOKING, event.reference(), Map.of(),
                event.at());
    }

    @ApplicationModuleListener
    void on(FulfilmentEvent.MoneyAdjusted event) {
        String moved = event.movedSales() && event.movedCost() ? "sales+cost"
                : event.movedSales() ? "sales" : "cost";
        record.execute(AuditAction.MONEY_ADJUSTED, event.by(), BOOKING, event.reference(),
                Map.of("moved", moved), event.at());
    }

    @ApplicationModuleListener
    void on(FulfilmentEvent.CustomerOwedMoney event) {
        if (event.by() == null) {
            return; // a system-computed debt (a cancellation's arithmetic) — credit's record, not the trail's
        }
        Map<String, String> detail = new LinkedHashMap<>();
        detail.put("amount", display(event.amount()));
        detail.put("reason", event.reason() == null ? null : event.reason().name());
        detail.put("note", event.note());
        record.execute(AuditAction.MONEY_OWED, event.by(), BOOKING, event.reference(), detail, event.at());
    }

    @ApplicationModuleListener
    void on(TripEvent.TripCancelled event) {
        if (event.byRole() != TripEvent.Role.ADMIN) {
            return;
        }
        record.execute(AuditAction.TRIP_CANCELLED, event.by(), BOOKING, event.reference(),
                cancellationDetail(event.refundToCustomer(), event.keptFromCustomer(), event.note()),
                event.at());
    }

    @ApplicationModuleListener
    void on(RideEvent.RideCancelled event) {
        if (event.byRole() != RideEvent.Role.ADMIN) {
            return;
        }
        record.execute(AuditAction.RIDE_CANCELLED, event.by(), BOOKING, event.reference(),
                cancellationDetail(event.refundToCustomer(), event.keptFromCustomer(), event.note()),
                event.at());
    }

    private static Map<String, String> cancellationDetail(Money refund, Money kept, String note) {
        Map<String, String> detail = new LinkedHashMap<>();
        detail.put("refundToCustomer", display(refund));
        detail.put("keptFromCustomer", display(kept));
        detail.put("note", note);
        return detail;
    }

    private static String display(Money money) {
        return money == null ? null : money.amount().toPlainString() + " " + money.currency();
    }
}
