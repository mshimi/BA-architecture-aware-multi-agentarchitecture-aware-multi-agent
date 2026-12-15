package com.example.demo.fulfilment.internal.queries.admin;

import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingKind;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionBooking;
import com.example.demo.fulfilment.internal.domain.excursion.Trip;
import com.example.demo.language.Language;
import com.example.demo.shared.annotations.Queries;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import com.example.demo.shared.infrastructure.audit.AuditRevision;
import org.hibernate.envers.AuditReader;
import org.hibernate.envers.AuditReaderFactory;
import org.hibernate.envers.RevisionType;
import org.hibernate.envers.query.AuditEntity;
import org.springframework.transaction.annotation.Transactional;

/**
 * The trip's audit trail, read into a change timeline. Envers stores whole snapshots per committed
 * revision; this reader extracts each snapshot's office-relevant facts into a flat label→value map and
 * diffs consecutive maps, so the wire carries what MOVED and never the whole trip again.
 *
 * <p>The facts deliberately read from the trip's public read surface — the same accessors every other
 * view uses — so what the timeline can say is exactly what the domain exposes, cost-side excluded where
 * the admin page excludes it. Values are flattened to display strings here because the diff IS the
 * product: two revisions differing only in how a figure is printed would be a bug in this class, not a
 * change on the trip.
 */
@Queries("fulfilmentTripVersionsReader")
public class TripVersionsReader {

    private final BookingRepository bookings;
    private final EntityManager entityManager;

    TripVersionsReader(BookingRepository bookings, EntityManager entityManager) {
        this.bookings = bookings;
        this.entityManager = entityManager;
    }

    /** The recorded revisions of {@code reference}'s trip, newest first — 404 unknown, 409 not an excursion. */
    @Transactional(readOnly = true)
    public TripVersionsView versions(String reference) {
        Booking booking = bookings.findByReference(reference)
                .orElseThrow(() -> new BookingException.BookingNotFound(reference));
        if (!(booking instanceof ExcursionBooking excursion)) {
            throw new BookingException.WrongKind(reference, BookingKind.EXCURSION, booking.kind());
        }
        Trip trip = excursion.trip();
        if (trip == null) {
            throw new BookingException.BookingNotFound(reference, "it holds no trip");
        }

        AuditReader audit = AuditReaderFactory.get(entityManager);
        @SuppressWarnings("unchecked")
        List<Object[]> revisions = audit.createQuery()
                .forRevisionsOfEntity(Trip.class, false, false)
                .add(AuditEntity.id().eq(trip.id()))
                .addOrder(AuditEntity.revisionNumber().asc())
                .getResultList();

        List<TripVersionsView.VersionView> versions = new ArrayList<>();
        Map<String, String> previous = null;
        for (Object[] row : revisions) {
            Trip snapshot = (Trip) row[0];
            AuditRevision revision = (AuditRevision) row[1];
            RevisionType type = (RevisionType) row[2];
            Map<String, String> facts = facts(snapshot);
            boolean mint = previous == null || type == RevisionType.ADD;
            versions.add(new TripVersionsView.VersionView(
                    revision.getId(),
                    Instant.ofEpochMilli(revision.getTimestamp()),
                    mint ? TripVersionsView.Kind.MINT : TripVersionsView.Kind.CHANGE,
                    actor(revision),
                    mint ? List.of() : diff(previous, facts)));
            previous = facts;
        }
        Collections.reverse(versions);
        return new TripVersionsView(trip.id(), versions.size(), versions);
    }

    // ── one snapshot, flattened to the facts an operator compares ────────────────────────────────

    private Map<String, String> facts(Trip trip) {
        Map<String, String> facts = new LinkedHashMap<>();
        facts.put("departure date", str(trip.schedule() == null ? null : trip.schedule().departureDate()));
        facts.put("time slot", trip.schedule() == null ? null : trip.schedule().timeSlot());
        facts.put("departure at", str(trip.schedule() == null ? null : trip.schedule().departureAt()));
        facts.put("adults", trip.party() == null ? null : String.valueOf(trip.party().adults()));
        facts.put("children (ages)", trip.party() == null || trip.party().childAges().isEmpty()
                ? "none"
                : trip.party().childAges().stream().map(String::valueOf).collect(Collectors.joining(", ")));
        facts.put("customer state", trip.customerState() == null || trip.customerState().status() == null
                ? null : trip.customerState().status().name());
        facts.put("supplier state", trip.supplierState() == null || trip.supplierState().status() == null
                ? null : trip.supplierState().status().name());
        facts.put("meeting point", trip.meetingPoint() == null
                ? null
                : join(english(trip.meetingPoint().description()), trip.meetingPoint().address()));
        facts.put("total sales", money(trip.totalSales() == null ? null : trip.totalSales().money()));
        facts.put("excursion sales", money(trip.tripSales() == null ? null : trip.tripSales().money()));
        facts.put("cancelled", trip.cancellation() == null ? "no"
                : trip.cancellation().reason() == null ? "yes" : "yes — " + trip.cancellation().reason().name());
        facts.put("review", trip.reviewRating() == null ? null : trip.reviewRating() + "/5");
        facts.put("form answers", trip.bookingFields() == null || trip.bookingFields().fields().isEmpty()
                ? null
                : trip.bookingFields().fields().stream()
                        .map(field -> field.code() + " = " + (field.answers().isEmpty() ? "—"
                                : field.answers().stream().map(a -> a.value()).collect(Collectors.joining(" / "))))
                        .collect(Collectors.joining("; ")));
        return facts;
    }

    /** What moved between two snapshots — nothing else travels. */
    private List<TripVersionsView.ChangeView> diff(Map<String, String> before, Map<String, String> after) {
        List<TripVersionsView.ChangeView> changes = new ArrayList<>();
        for (Map.Entry<String, String> fact : after.entrySet()) {
            String was = before.get(fact.getKey());
            if (!Objects.equals(was, fact.getValue())) {
                changes.add(new TripVersionsView.ChangeView(fact.getKey(), was, fact.getValue()));
            }
        }
        return changes;
    }

    /** The revision's stamp, or null when every field is — a system act needs no actor block. */
    private static TripVersionsView.ActorView actor(AuditRevision revision) {
        if (revision.actorId() == null && revision.actorName() == null && revision.actorRole() == null) {
            return null;
        }
        return new TripVersionsView.ActorView(revision.actorId(), revision.actorName(), revision.actorRole());
    }

    private static String str(Object value) {
        return value == null ? null : value.toString();
    }

    private static String money(Money money) {
        return money == null ? null : money.currency().name() + " " + money.amount();
    }

    private static String english(Translated<String> value) {
        if (value == null || value.raw().isEmpty()) {
            return null;
        }
        return value.raw().getOrDefault(Language.ENGLISH, value.raw().values().iterator().next());
    }

    private static String join(String a, String b) {
        if (a == null && b == null) {
            return null;
        }
        if (a == null) {
            return b;
        }
        return b == null ? a : a + " · " + b;
    }
}
