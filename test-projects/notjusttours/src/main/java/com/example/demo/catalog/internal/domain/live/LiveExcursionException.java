package com.example.demo.catalog.internal.domain.live;

import java.util.UUID;

/**
 * The domain exceptions raised by the {@code live} subdomain (the storefront projection) when a command targets
 * a projection that is not there. A sealed hierarchy (all permitted subtypes live in this file). Unchecked
 * (extends {@link RuntimeException}); the {@code live}-side counterpart of
 * {@link com.example.demo.catalog.internal.domain.commercials.CommercialsException} and
 * {@link com.example.demo.catalog.internal.domain.excursion.ExcursionException}.
 */
public abstract sealed class LiveExcursionException extends RuntimeException {

    protected LiveExcursionException(String message) {
        super(message);
    }

    /** No live projection row exists for the given excursion id. */
    public static final class LiveExcursionNotFound extends LiveExcursionException {
        public LiveExcursionNotFound(UUID excursionId) {
            super("no live projection for excursion: " + excursionId);
        }
    }

    /** The excursion to project does not exist, so it cannot be made live. */
    public static final class ExcursionNotFound extends LiveExcursionException {
        public ExcursionNotFound(UUID excursionId) {
            super("cannot make live: no excursion " + excursionId);
        }
    }

    /** The excursion is not published, so it cannot be made live. */
    public static final class ExcursionNotPublished extends LiveExcursionException {
        public ExcursionNotPublished(UUID excursionId) {
            super("cannot make live: excursion " + excursionId + " is not published");
        }
    }
}
