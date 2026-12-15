package com.example.demo.fulfilment.internal.queries.review;

import com.example.demo.fulfilment.BookingReviewFacts;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionBooking;
import com.example.demo.fulfilment.internal.domain.excursion.Trip;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import com.example.demo.fulfilment.internal.domain.service.Place;
import com.example.demo.fulfilment.internal.domain.transfer.Ride;
import com.example.demo.fulfilment.internal.domain.transfer.TransferBooking;
import com.example.demo.geography.LocationType;
import com.example.demo.shared.annotations.Queries;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.transaction.annotation.Transactional;

/**
 * The {@link BookingReviewFacts} implementation — the same load shape as the customer reader: owner-scoped
 * (foreign ≡ unknown), and the lazy trip read stays inside the read-only transaction because open-in-view
 * is off.
 */
@Queries("fulfilmentBookingReviewFactsReader")
class BookingReviewFactsReader implements BookingReviewFacts {

    private final BookingRepository bookings;

    BookingReviewFactsReader(BookingRepository bookings) {
        this.bookings = bookings;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ExcursionSubject> excursionSubject(String bookingReference, UUID customerId) {
        return bookings.findByReference(bookingReference)
                .filter(booking -> booking.isOwnedBy(customerId))
                .filter(ExcursionBooking.class::isInstance)
                .map(booking -> ((ExcursionBooking) booking).trip())
                .filter(Objects::nonNull)
                .map(BookingReviewFactsReader::subject);
    }

    private static ExcursionSubject subject(Trip trip) {
        return new ExcursionSubject(
                trip.inCustomerState(CustomerState.Status.COMPLETED),
                trip.excursionRef() == null ? null : trip.excursionRef().excursionId(),
                trip.excursionRef() == null ? null : trip.excursionRef().slug(),
                trip.supplierId());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TransferSubject> transferSubject(String bookingReference, UUID customerId) {
        return bookings.findByReference(bookingReference)
                .filter(booking -> booking.isOwnedBy(customerId))
                .filter(TransferBooking.class::isInstance)
                .map(booking -> subject((TransferBooking) booking));
    }

    /** legIndex is the position in the append-only ride list — stable forever, so safe to key reviews on. */
    private static TransferSubject subject(TransferBooking booking) {
        List<Ride> rides = booking.rides();
        return new TransferSubject(IntStream.range(0, rides.size())
                .mapToObj(index -> leg(index, rides.get(index)))
                .toList());
    }

    private static TransferLeg leg(int legIndex, Ride ride) {
        return new TransferLeg(legIndex,
                ride.inCustomerState(CustomerState.Status.COMPLETED),
                ride.id(),
                ride.routeRef() == null ? null : ride.routeRef().routeId(),
                ride.routeRef() == null ? null : ride.routeRef().supplierId(),
                placeType(ride.from()),
                placeType(ride.to()),
                null); // the frozen vehicle snapshot carries no id yet — see the port's javadoc
    }

    /** Frozen internal type → public geography enum, by name; a name geography dropped folds to null. */
    private static LocationType placeType(Place place) {
        if (place == null || place.type() == null) {
            return null;
        }
        try {
            return LocationType.valueOf(place.type().name());
        } catch (IllegalArgumentException gone) {
            return null;
        }
    }
}
