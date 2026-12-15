package com.example.demo.excursionref.internal.queries;

import com.example.demo.excursionref.BookingFieldView;
import com.example.demo.excursionref.internal.domain.bookingfield.BookingField;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * Read-only projection of {@link BookingField} into {@link BookingFieldView.Detail} (CQRS read side). Loads the
 * full ordered list; active / by-id / by-type / search are derived in memory (cached via
 * {@code ExcursionRefDetailCache}).
 */
interface BookingFieldReadRepository extends Repository<BookingField, UUID> {

    String SELECT = "select new com.example.demo.excursionref.BookingFieldView$Detail("
            + "b.id, b.code, b.type, b.selectOptions, b.active, b.sortOrder, b.label, b.placeholder, b.helpText, "
            + "b.prefillSource) "
            + "from BookingField b ";

    @Query(SELECT + "order by b.sortOrder, b.code")
    List<BookingFieldView.Detail> findAllDetails();
}
