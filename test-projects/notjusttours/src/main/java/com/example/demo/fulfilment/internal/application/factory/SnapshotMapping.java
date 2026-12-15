package com.example.demo.fulfilment.internal.application.factory;

import com.example.demo.cart.CancellationSnapshot;
import com.example.demo.cart.PickupSnapshot;
import com.example.demo.fulfilment.internal.domain.service.BookingFields;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationPolicy;
import com.example.demo.fulfilment.internal.domain.service.LocationType;
import com.example.demo.fulfilment.internal.domain.money.MarkedUpPrice;
import com.example.demo.fulfilment.internal.domain.service.Party;
import com.example.demo.fulfilment.internal.domain.service.Place;
import com.example.demo.shared.domain.Ids;
import java.util.List;
import java.util.UUID;

/**
 * The cart-snapshot → domain translations both factories share. Pure functions; every method is null-tolerant,
 * because a frozen snapshot may predate the field it is asked for.
 */
final class SnapshotMapping {

    private SnapshotMapping() {
    }

    static Party party(com.example.demo.cart.Party party) {
        return party == null ? null : Party.of(party.adults(), party.children());
    }

    static MarkedUpPrice price(com.example.demo.cart.MarkedUpPrice price) {
        return price == null ? null
                : MarkedUpPrice.of(price.cost(), price.markupPercentage(), price.markupAmount(), price.sales());
    }

    static Place place(PickupSnapshot snapshot) {
        if (snapshot == null) {
            return null;
        }
        return Place.of(snapshot.id(), snapshot.name(), locationType(snapshot.type()), snapshot.areaId());
    }

    static LocationType locationType(com.example.demo.geography.LocationType type) {
        return type == null ? null : LocationType.valueOf(type.name());
    }

    /**
     * The frozen tiers, each given an identity of its own so a cancellation can name the tier it applied, and
     * each <strong>resolved to a deadline</strong> against {@code serviceMoment} — the moment the service was
     * sold to happen at. Once written the deadline no longer moves, so rescheduling the service cannot hand
     * back a refund window the customer had already spent.
     *
     * <p>A service with no knowable moment leaves the deadlines null, and a null deadline never applies: with
     * nothing to measure the term against there is no honest way to say the window is still open.
     */
    static CancellationPolicy policy(CancellationSnapshot snapshot, java.time.LocalDateTime serviceMoment) {
        if (snapshot == null) {
            return null;
        }
        List<CancellationPolicy.Tier> tiers = snapshot.tiers().stream()
                .map(tier -> CancellationPolicy.Tier.of(Ids.newId(), tier.hoursBeforeDeparture(),
                        serviceMoment == null ? null
                                : serviceMoment.minusHours(tier.hoursBeforeDeparture()),
                        tier.refundPercent()))
                .toList();
        return CancellationPolicy.of(snapshot.id(), snapshot.name(), tiers);
    }

    static BookingFields fields(com.example.demo.cart.BookingFields fields) {
        if (fields == null) {
            return null;
        }
        BookingFields.AmendmentRule rule = fields.amendment() == null ? null
                : BookingFields.AmendmentRule.of(
                        BookingFields.AmendmentRule.Policy.valueOf(fields.amendment().policy().name()),
                        fields.amendment().hoursBeforeStart());
        List<BookingFields.Field> mapped = fields.fields().stream()
                .map(SnapshotMapping::field)
                .toList();
        return BookingFields.of(rule, mapped);
    }

    private static BookingFields.Field field(com.example.demo.cart.BookingFields.Field field) {
        List<BookingFields.Answer> answers = field.answers().stream()
                .map(answer -> BookingFields.Answer.of(
                        answer.participantIndex() == null ? 0 : answer.participantIndex(), answer.value()))
                .toList();
        return BookingFields.Field.of(field.code(), field.label(),
                field.type() == null ? null : BookingFields.FieldType.valueOf(field.type().name()),
                field.options(), field.required(), scope(field.scope()), answers);
    }

    private static BookingFields.Scope scope(com.example.demo.cart.BookingFields.Scope scope) {
        if (scope == null) {
            return null;
        }
        return switch (scope) {
            case PER_BOOKING -> BookingFields.Scope.PER_TRIP;
            case PER_PARTICIPANT -> BookingFields.Scope.PER_TRAVELLER;
        };
    }
}
