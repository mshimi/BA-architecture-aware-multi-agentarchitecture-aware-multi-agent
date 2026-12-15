package com.example.demo.excursionref.internal.domain.bookingfield;

import java.util.Optional;
import java.util.UUID;

/** Domain repository (port) for the {@link BookingField} aggregate. */
public interface BookingFieldRepository {

    BookingField save(BookingField field);

    Optional<BookingField> findById(UUID id);

    boolean existsByCode(String code);
}
