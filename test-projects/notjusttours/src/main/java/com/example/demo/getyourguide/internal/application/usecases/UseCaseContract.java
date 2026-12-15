package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.domain.booking.BookingState;
import com.example.demo.getyourguide.internal.domain.booking.PickupDetails;
import com.example.demo.getyourguide.internal.domain.booking.SupplierBookingReference;
import com.example.demo.getyourguide.internal.domain.booking.Ticket;
import com.example.demo.getyourguide.internal.domain.booking.Traveler;
import com.example.demo.getyourguide.internal.domain.inventory.CapacityPolicy;
import com.example.demo.getyourguide.internal.domain.inventory.CapacityUnit;
import com.example.demo.getyourguide.internal.domain.inventory.InventoryBucketReference;
import com.example.demo.getyourguide.internal.domain.inventory.InventoryDayId;
import com.example.demo.getyourguide.internal.domain.product.ExcursionMapping;
import com.example.demo.getyourguide.internal.domain.product.OptionConfiguration;
import com.example.demo.getyourguide.internal.domain.product.OptionState;
import com.example.demo.getyourguide.internal.domain.product.ProductContent;
import com.example.demo.getyourguide.internal.domain.product.ProductState;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.product.connection.RemoteActivityLink;
import com.example.demo.getyourguide.internal.domain.product.connection.RemoteConnectionState;
import com.example.demo.getyourguide.internal.domain.product.connection.RemoteOptionLink;
import com.example.demo.getyourguide.internal.domain.product.pricing.CategoryRetailPrice;
import com.example.demo.getyourguide.internal.domain.product.pricing.RetailQuote;
import com.example.demo.getyourguide.internal.domain.reservation.ReservationState;
import com.example.demo.getyourguide.internal.domain.reservation.SupplierReservationReference;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.getyourguide.internal.domain.shared.Departure;
import com.example.demo.getyourguide.internal.domain.shared.GygReferences;
import com.example.demo.getyourguide.internal.domain.shared.OptionSnapshot;
import com.example.demo.getyourguide.internal.domain.shared.ParticipantConfiguration;
import com.example.demo.getyourguide.internal.domain.shared.SelectedDeparture;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * Shared input/result shapes for the application contracts, without behavior.
 *
 * <p>These are local application types, not Supplier API DTOs or persisted entities.
 * The trusted adapter supplies the authenticated environment and actor; caller input
 * is not authorization. Domain aggregates stay behind the application boundary.
 * Records are structural only: validation, defensive collection copying and invariants
 * will be added with implementation. Callers must not mutate supplied collections.
 */
public interface UseCaseContract {

    /** Audited command identity; query callers may use an empty commandKey. */
    record AdminContext(ChannelEnvironment environment, UUID actorId, Optional<String> commandKey) {}

    /** Local business/operational failure, mapped to protocol errors by adapters. */
    record Failure(FailureKind kind, String message, List<Issue> issues) {}

    /** Shared failure categories; precise per-operation rules are documented on each interface. */
    enum FailureKind {
        NOT_FOUND, FORBIDDEN, INVALID_INPUT, INVALID_TICKET_CATEGORY, INVALID_PARTICIPANTS_CONFIGURATION, VERSION_CONFLICT, IDEMPOTENCY_CONFLICT,
        INVALID_STATE, NOT_READY, INELIGIBLE, UNSUPPORTED_DEPARTURE, CUTOFF_REACHED,
        PRICE_UNAVAILABLE, PRICE_MISMATCH, INSUFFICIENT_CAPACITY, RESERVATION_EXPIRED,
        BOOKING_REDEEMED, BOOKING_IN_PAST, REFERENCE_MISMATCH, SOURCE_UNAVAILABLE, REMOTE_FAILURE, INTERNAL_FAILURE
    }

    /** Machine-readable local issue with a field/path and human-readable explanation. */
    record Issue(String code, String field, String message) {}

    /** Configuration completeness only; it does not imply live capacity or remote publication. */
    record ReadinessReport(boolean ready, List<Issue> issues) {}

    /** Effective source/channel permission for new sales, independent of dated capacity. */
    record EligibilityReport(boolean eligible, List<Issue> issues) {}

    /** Read view of the aggregate without returning the mutable aggregate itself. */
    record ProductView(UUID id, long version, ChannelEnvironment environment, ProductContent content,
                       ProductState state, Optional<RemoteActivityLink> remoteActivity,
                       List<OptionView> options) {}

    /** A draft can have no configuration; source mapping and supplier identity remain stable. */
    record OptionView(UUID id, SupplierProductId supplierProductId, Translated<String> title, Translated<String> description,
                      OptionState state, long configurationRevision, ExcursionMapping mapping,
                      Optional<OptionConfiguration> configuration, Optional<RemoteOptionLink> remoteOption,
                      RemoteConnectionState remoteConnectionState) {}

    /** Discovery metadata groups a parent listing with one eligible option. */
    record SupplierOptionView(UUID productId, ProductContent productContent, OptionView option) {}

    /** An advertised dated start; empty prices/capacity require explicit diagnostic issues. */
    record OccurrenceView(Departure departure, Optional<SelectedDeparture> selectedDeparture,
                          boolean sellable, List<Issue> issues, Optional<Duration> cutoff,
                          List<CategoryRetailPrice> retailPrices, Optional<CapacityUnit> capacityUnit,
                          Optional<Integer> vacancies, Optional<RetailQuote> sampleQuote) {}

    /** Day capacity view exposes pooled or independent buckets without adding their vacancies. */
    record InventoryDayView(InventoryDayId id, long version, ZoneId zone, CapacityUnit unit,
                            CapacityPolicy capacity, List<BucketView> buckets) {}

    /** Remaining units account for live holds and confirmed commitments at read time. */
    record BucketView(InventoryBucketReference bucket, int allocatedUnits, int heldUnits,
                      int confirmedUnits, int availableUnits) {}

    /** Frozen promise and expiry returned by reserve or authorized hold inspection. */
    record ReservationView(UUID id, long version, ChannelEnvironment environment,
                           SupplierReservationReference reference, GygReferences gygReferences,
                           OptionSnapshot option, SelectedDeparture departure,
                           ParticipantConfiguration participants, RetailQuote quote,
                           ReservationState state, Instant createdAt, Instant expiresAt) {}

    /** Frozen sold facts and stable tickets; traveler data requires authorized access. */
    record BookingView(UUID id, long version, ChannelEnvironment environment,
                       SupplierBookingReference reference, SupplierReservationReference reservationReference,
                       GygReferences gygReferences, OptionSnapshot option, SelectedDeparture departure,
                       ParticipantConfiguration participants, RetailQuote acceptedPrice,
                       List<Traveler> travelers, Optional<PickupDetails> pickup, List<Ticket> tickets,
                       BookingState state, Instant confirmedAt, Optional<Instant> cancelledAt) {}

    /** Explicit target avoids using a null option ID to mean the whole product. */
    sealed interface SalesTarget permits ProductTarget, OptionTarget {}

    /** Parent-level intent gates all owned options. */
    record ProductTarget(UUID productId) implements SalesTarget {}

    /** Child changes still require the owning product version. */
    record OptionTarget(UUID productId, UUID optionId) implements SalesTarget {}

    /** Positive bounded limit; an empty cursor starts a query. */
    record PageRequest(int limit, Optional<String> cursor) {}

    /** Empty nextCursor means there is no further page at this point. */
    record Page<T>(List<T> items, Optional<String> nextCursor) {}
}
