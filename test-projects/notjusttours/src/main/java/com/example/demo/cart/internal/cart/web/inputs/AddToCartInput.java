package com.example.demo.cart.internal.cart.web.inputs;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Body for adding an item to the storefront cart ({@code POST /api/cart/items}). Carries the {@link ServiceType}
 * plus the matching per-service payload — an {@link ExcursionServiceInput} for an excursion, a
 * {@link TransferServiceInput} for a transfer.
 *
 * <p>A class (not a record) so it can carry the {@code @AssertTrue} cross-field check: the payload matching
 * {@code serviceType} must be present.
 */
public class AddToCartInput {

    @NotNull(message = "serviceType is required")
    private final ServiceType serviceType;

    @Valid
    private final ExcursionServiceInput excursion;

    @Valid
    private final TransferServiceInput transfer;

    /** The number of adults in the party (at least one). */
    @Positive(message = "adults must be at least 1")
    private final int adults;

    /** The children's ages (one entry per child, each 0–17); {@code null} when there are no children. */
    private final List<@PositiveOrZero(message = "a child age must not be negative")
            @Max(value = 17, message = "a child must be under 18") Integer> children;

    public AddToCartInput(ServiceType serviceType, ExcursionServiceInput excursion, TransferServiceInput transfer,
            int adults, List<Integer> children) {
        this.serviceType = serviceType;
        this.excursion = excursion;
        this.transfer = transfer;
        this.adults = adults;
        this.children = children;
    }

    public ServiceType serviceType() {
        return serviceType;
    }

    public ExcursionServiceInput excursion() {
        return excursion;
    }

    public TransferServiceInput transfer() {
        return transfer;
    }

    public int adults() {
        return adults;
    }

    public List<Integer> children() {
        return children;
    }

    /** The service payload matching {@code serviceType} must be present: excursion for EXCURSION, transfer for TRANSFER. */
    @AssertTrue(message = "the service payload must match serviceType (excursion for EXCURSION, transfer for TRANSFER)")
    public boolean isServicePayloadPresent() {
        if (serviceType == null) {
            return true; // @NotNull already reports the missing serviceType
        }
        return switch (serviceType) {
            case EXCURSION -> excursion != null;
            case TRANSFER -> transfer != null;
        };
    }

    /** The kind of service being added to the cart. */
    public enum ServiceType {
        EXCURSION,
        TRANSFER
    }

    /** The payload for adding an excursion to the cart: which excursion, on what departure, with an optional pickup. */
    public static class ExcursionServiceInput {

        @NotNull(message = "excursionSlug is required")
        private final String excursionSlug;

        @NotNull(message = "date is required")
        private final LocalDate date;

        @NotBlank(message = "timeSlot is required")
        @Pattern(regexp = "^([01][0-9]|2[0-3]):[0-5][05]$",
                message = "timeSlot must be HH:mm with minutes in 5-minute steps (00, 05, ..., 55)")
        private final String timeSlot;

        /** Optional pickup place (transfer area) id; {@code null} when no pickup is chosen. */
        private final UUID pickupPlaceId;

        public ExcursionServiceInput(String excursionSlug, LocalDate date, String timeSlot, UUID pickupPlaceId) {
            this.excursionSlug = excursionSlug;
            this.date = date;
            this.timeSlot = timeSlot;
            this.pickupPlaceId = pickupPlaceId;
        }

        public String excursionSlug() {
            return excursionSlug;
        }

        public LocalDate date() {
            return date;
        }

        public String timeSlot() {
            return timeSlot;
        }

        public UUID pickupPlaceId() {
            return pickupPlaceId;
        }
    }

    /**
     * The payload for adding a transfer to the cart: one way (one-way) or two (round trip — outbound then return),
     * plus any journey-wide extras. The party (adults / children) comes from the enclosing {@link AddToCartInput};
     * the price is re-quoted server-side from each way's {@code tripId} and is never taken from the client. The
     * direction is inferred from the number of ways (one → one-way, two → round trip).
     */
    public static class TransferServiceInput {

        /** The ways to book, in order: index 0 is the outbound, index 1 the return. One way = one-way, two = round trip. */
        @NotEmpty(message = "at least one way is required")
        @Size(max = 2, message = "a transfer has at most two ways (outbound + return)")
        private final List<@Valid Way> ways;

        /** Journey-wide selected extra ids (e.g. a child seat); {@code null} when none are chosen. */
        private final List<UUID> extras;

        public TransferServiceInput(List<Way> ways, List<UUID> extras) {
            this.ways = ways;
            this.extras = extras;
        }

        public List<Way> ways() {
            return ways;
        }

        public List<UUID> extras() {
            return extras;
        }

        /**
         * One way of the journey — the live transfer the visitor selected, its exact pickup / drop-off places, and
         * the pickup date and time. {@code pickupPlaceId} / {@code dropoffPlaceId} are geography LOCATION ids (the
         * search's start / target locations); {@code tripId} is the chosen option's id from the search results. The
         * price comes from re-quoting the {@code tripId}, so it is not carried here.
         */
        public static class Way {

            @NotNull(message = "tripId is required")
            private final UUID tripId;

            @NotNull(message = "pickupPlaceId is required")
            private final UUID pickupPlaceId;

            @NotNull(message = "dropoffPlaceId is required")
            private final UUID dropoffPlaceId;

            @NotNull(message = "date is required")
            private final LocalDate date;

            @NotNull(message = "time is required")
            private final LocalTime time;

            public Way(UUID tripId, UUID pickupPlaceId, UUID dropoffPlaceId, LocalDate date, LocalTime time) {
                this.tripId = tripId;
                this.pickupPlaceId = pickupPlaceId;
                this.dropoffPlaceId = dropoffPlaceId;
                this.date = date;
                this.time = time;
            }

            public UUID tripId() {
                return tripId;
            }

            public UUID pickupPlaceId() {
                return pickupPlaceId;
            }

            public UUID dropoffPlaceId() {
                return dropoffPlaceId;
            }

            public LocalDate date() {
                return date;
            }

            public LocalTime time() {
                return time;
            }
        }
    }
}
