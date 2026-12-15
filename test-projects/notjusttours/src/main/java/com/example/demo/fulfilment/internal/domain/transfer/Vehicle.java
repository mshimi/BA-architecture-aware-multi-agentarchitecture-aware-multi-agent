package com.example.demo.fulfilment.internal.domain.transfer;

import java.util.UUID;

/**
 * The vehicle a customer was promised, frozen as it read when the ride was sold. A supplier who retires the car
 * cannot retroactively change what was shown and paid for.
 *
 * <p>A record because it is stored as JSONB.
 */
public record Vehicle(

        /** The class of vehicle — what the customer actually chose between. */
        String category,

        /** The make, where one was given. */
        String make,

        /** The model, where one was given. */
        String model,

        /** How many people it seats. */
        int maxPax,

        /** The picture shown at the time. */
        UUID imageId,

        /** What it comes with. */
        Features features) {

    public static Vehicle of(String category, String make, String model, int maxPax, UUID imageId,
            Features features) {
        return new Vehicle(category, make, model, maxPax, imageId, features);
    }

    /** The amenities a vehicle was advertised with. */
    public record Features(boolean airConditioning, boolean wifi, boolean childSeat, boolean wheelchairAccessible) {

        public static Features of(boolean airConditioning, boolean wifi, boolean childSeat,
                boolean wheelchairAccessible) {
            return new Features(airConditioning, wifi, childSeat, wheelchairAccessible);
        }
    }
}
