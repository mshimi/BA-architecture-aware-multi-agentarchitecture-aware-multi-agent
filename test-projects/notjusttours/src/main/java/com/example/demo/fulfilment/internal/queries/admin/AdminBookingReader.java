package com.example.demo.fulfilment.internal.queries.admin;

import com.example.demo.fulfilment.internal.domain.agreement.AgreementStatus;
import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingKind;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.agreement.BookingState;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionBooking;
import com.example.demo.fulfilment.internal.domain.transfer.Ride;
import com.example.demo.fulfilment.internal.domain.transfer.TransferBooking;
import com.example.demo.fulfilment.internal.external.SupplierGateway;
import com.example.demo.shared.annotations.Queries;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.annotation.Transactional;

/**
 * The office's booking reads: the paged searchable list, the headline counts, and the one-booking
 * detail. Load and mapping share one read-only transaction — the children are lazy and open-in-view is
 * off. Supplier names are resolved once per call through the gateway, never per row.
 */
@Queries("fulfilmentAdminBookingReader")
public class AdminBookingReader {

    private final BookingRepository bookings;
    private final AdminBookingQueriesJPA queries;
    private final AdminBookingMapper mapper;
    private final SupplierGateway suppliers;

    AdminBookingReader(BookingRepository bookings, AdminBookingQueriesJPA queries,
            AdminBookingMapper mapper, SupplierGateway suppliers) {
        this.bookings = bookings;
        this.queries = queries;
        this.mapper = mapper;
        this.suppliers = suppliers;
    }

    /** The full admin view of one booking — empty when the reference names nothing. */
    @Transactional(readOnly = true)
    public Optional<AdminBookingView> find(String reference) {
        return bookings.findByReference(reference)
                .map(booking -> mapper.toView(booking, suppliers.nameResolver(supplierIds(booking))));
    }

    /**
     * The searchable list, newest bookings first. Every filter is optional; {@code q} matches the
     * booking reference or the order reference, case-blind.
     */
    @Transactional(readOnly = true)
    public com.example.demo.shared.Page<AdminBookingRowView> search(String q, BookingKind kind,
            BookingState.Status workStatus, AgreementStatus agreementStatus,
            LocalDate bookedFrom, LocalDate bookedTo, int page, int size) {
        Specification<Booking> spec = specification(q, kind, workStatus, agreementStatus,
                bookedFrom, bookedTo);
        org.springframework.data.domain.Page<Booking> found = queries.findAll(spec,
                PageRequest.of(page, size,
                        Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        List<AdminBookingRowView> rows = found.getContent().stream()
                .map(mapper::toRow)
                .filter(Objects::nonNull)
                .toList();
        return new com.example.demo.shared.Page<>(rows, page, size, found.getTotalElements());
    }

    /** The headline chips — counts over the whole table, one grouped query. */
    @Transactional(readOnly = true)
    public AdminBookingStatsView stats() {
        long total = 0;
        long open = 0;
        long closed = 0;
        long blocked = 0;
        long cancelled = 0;
        for (Object[] row : queries.countByStates()) {
            BookingState.Status work = (BookingState.Status) row[0];
            AgreementStatus agreement = (AgreementStatus) row[1];
            long count = (long) row[2];
            total += count;
            if (work == BookingState.Status.OPEN) {
                open += count;
            } else if (work == BookingState.Status.CLOSED) {
                closed += count;
            } else if (work == BookingState.Status.BLOCKED) {
                blocked += count;
            }
            if (agreement == AgreementStatus.CANCELLED) {
                cancelled += count;
            }
        }
        return new AdminBookingStatsView(total, open, closed, blocked, cancelled);
    }

    private Specification<Booking> specification(String q, BookingKind kind,
            BookingState.Status workStatus, AgreementStatus agreementStatus,
            LocalDate bookedFrom, LocalDate bookedTo) {
        return (root, query, cb) -> {
            List<Predicate> where = new ArrayList<>();
            if (q != null && !q.isBlank()) {
                String needle = "%" + q.trim().toUpperCase() + "%";
                where.add(cb.or(
                        cb.like(cb.upper(root.get("reference").get("value")), needle),
                        cb.like(cb.upper(root.get("orderReference")), needle)));
            }
            if (kind == BookingKind.EXCURSION) {
                where.add(cb.equal(root.type(), ExcursionBooking.class));
            } else if (kind == BookingKind.TRANSFER) {
                where.add(cb.equal(root.type(), TransferBooking.class));
            }
            if (workStatus != null) {
                where.add(cb.equal(root.get("state").get("status"), workStatus));
            }
            if (agreementStatus != null) {
                where.add(cb.equal(root.get("agreementStatus"), agreementStatus));
            }
            // The list's dates are the office's calendar days; the column is an instant. UTC midnight is
            // the module's honest floor — there is no timezone concept anywhere yet (root review).
            if (bookedFrom != null) {
                where.add(cb.greaterThanOrEqualTo(root.get("createdAt"),
                        bookedFrom.atStartOfDay().toInstant(ZoneOffset.UTC)));
            }
            if (bookedTo != null) {
                where.add(cb.lessThan(root.get("createdAt"),
                        bookedTo.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)));
            }
            return cb.and(where.toArray(Predicate[]::new));
        };
    }

    /** Every supplier this booking touches — one gateway call resolves the whole detail. */
    private Set<UUID> supplierIds(Booking booking) {
        Set<UUID> ids = new HashSet<>();
        if (booking instanceof ExcursionBooking excursion && excursion.trip() != null) {
            ids.add(excursion.trip().supplierId());
        }
        if (booking instanceof TransferBooking transfer) {
            for (Ride ride : transfer.rides()) {
                ids.add(ride.supplierId());
            }
        }
        ids.remove(null);
        return ids;
    }
}
