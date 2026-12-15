package com.example.demo.fulfilment.internal.queries.admin;

import com.example.demo.fulfilment.internal.domain.excursion.ExcursionBooking;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import com.example.demo.fulfilment.internal.domain.lifecycle.SupplierState;
import com.example.demo.fulfilment.internal.domain.transfer.Ride;
import com.example.demo.fulfilment.internal.domain.transfer.TransferBooking;
import com.example.demo.fulfilment.internal.external.SupplierGateway;
import com.example.demo.shared.annotations.Queries;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

/**
 * The day boards — every trip and every drive inside a date window, as flat rows the ops screens scan.
 *
 * <p>The window is CLOSED before it reaches SQL: {@code from} defaults to today, an absent {@code to}
 * becomes a year out — an "open-ended" board is really "the future", and a bounded query needs no
 * nullable parameters. Status filters and the reference search are applied in memory: a day window is
 * small by nature (a board is a day's work), and teaching SQL four optional multi-value filters buys
 * nothing at that size.
 */
@Queries("fulfilmentAdminBoardReader")
public class AdminBoardReader {

    /** How far an open-ended board looks ahead — a year is "everything that is actually planned". */
    private static final int OPEN_WINDOW_YEARS = 1;

    private final AdminBookingQueriesJPA queries;
    private final AdminBookingMapper mapper;
    private final SupplierGateway suppliers;
    private final Clock clock;

    AdminBoardReader(AdminBookingQueriesJPA queries, AdminBookingMapper mapper,
            SupplierGateway suppliers, Clock clock) {
        this.queries = queries;
        this.mapper = mapper;
        this.suppliers = suppliers;
        this.clock = clock;
    }

    /** The excursion day board. */
    @Transactional(readOnly = true)
    public AdminBoardView.Board<AdminBoardView.TripRow> trips(LocalDate from, LocalDate to,
            Set<SupplierState.Status> supplierStatuses, Set<CustomerState.Status> customerStatuses,
            String q) {
        Window window = window(from, to);
        List<ExcursionBooking> departing = queries.excursionsDeparting(window.from(), window.to());

        List<ExcursionBooking> matching = departing.stream()
                .filter(booking -> booking.trip() != null)
                .filter(booking -> matchesReference(booking.referenceValue(), q))
                .filter(booking -> matches(supplierStatuses, booking.trip().supplierState() == null ? null
                        : booking.trip().supplierState().status()))
                .filter(booking -> matches(customerStatuses, booking.trip().customerState() == null ? null
                        : booking.trip().customerState().status()))
                .toList();

        Function<UUID, String> names = suppliers.nameResolver(matching.stream()
                .map(booking -> booking.trip().supplierId())
                .collect(Collectors.toSet()));
        return new AdminBoardView.Board<>(window.from(), window.to(), matching.stream()
                .map(booking -> mapper.toTripRow(booking, names))
                .filter(Objects::nonNull)
                .toList());
    }

    /** The drives day board. */
    @Transactional(readOnly = true)
    public AdminBoardView.Board<AdminBoardView.RideRow> rides(LocalDate from, LocalDate to,
            Set<SupplierState.Status> supplierStatuses, Set<CustomerState.Status> customerStatuses,
            String q) {
        Window window = window(from, to);
        List<Ride> driving = queries.ridesDriving(window.from(), window.to());

        record Row(TransferBooking booking, Ride ride) {
        }
        List<Row> matching = driving.stream()
                .map(ride -> new Row(ride.booking(), ride))
                .filter(row -> row.booking() != null)
                .filter(row -> matchesReference(row.booking().referenceValue(), q))
                .filter(row -> matches(supplierStatuses, row.ride().supplierState() == null ? null
                        : row.ride().supplierState().status()))
                .filter(row -> matches(customerStatuses, row.ride().customerState() == null ? null
                        : row.ride().customerState().status()))
                .toList();

        Function<UUID, String> names = suppliers.nameResolver(matching.stream()
                .map(row -> row.ride().supplierId())
                .collect(Collectors.toSet()));
        return new AdminBoardView.Board<>(window.from(), window.to(), matching.stream()
                .map(row -> mapper.toRideRow(row.booking(), row.ride(), names))
                .toList());
    }

    private Window window(LocalDate from, LocalDate to) {
        LocalDate start = from == null ? LocalDate.now(clock) : from;
        LocalDate end = to == null ? start.plusYears(OPEN_WINDOW_YEARS) : to;
        return new Window(start, end.isBefore(start) ? start : end);
    }

    private record Window(LocalDate from, LocalDate to) {
    }

    private static boolean matchesReference(String reference, String q) {
        return q == null || q.isBlank()
                || (reference != null && reference.toUpperCase().contains(q.trim().toUpperCase()));
    }

    private static <T> boolean matches(Set<T> wanted, T actual) {
        return wanted == null || wanted.isEmpty() || wanted.contains(actual);
    }
}
