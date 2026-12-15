package com.example.demo.excursionref.internal.infrastructure;

import com.example.demo.excursionref.internal.domain.bookingfield.BookingField;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link BookingField}. Package-private — used only by the adapter. */
interface BookingFieldJpaRepository extends JpaRepository<BookingField, UUID> {

    boolean existsByCode(String code);
}
