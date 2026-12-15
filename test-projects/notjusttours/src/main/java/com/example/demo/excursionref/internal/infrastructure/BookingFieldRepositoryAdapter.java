package com.example.demo.excursionref.internal.infrastructure;

import com.example.demo.excursionref.internal.domain.bookingfield.BookingField;
import com.example.demo.excursionref.internal.domain.bookingfield.BookingFieldRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link BookingFieldRepository} over {@link BookingFieldJpaRepository}. */
@Repository
class BookingFieldRepositoryAdapter implements BookingFieldRepository {

    private final BookingFieldJpaRepository jpa;

    BookingFieldRepositoryAdapter(BookingFieldJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public BookingField save(BookingField field) {
        return jpa.save(field);
    }

    @Override
    public Optional<BookingField> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public boolean existsByCode(String code) {
        return jpa.existsByCode(code);
    }
}
