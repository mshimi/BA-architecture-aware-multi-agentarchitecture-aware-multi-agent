package com.example.demo.cart.internal.external;

import com.example.demo.cart.BookingFields;
import com.example.demo.excursionref.BookingFieldType;
import com.example.demo.excursionref.BookingFieldView;
import com.example.demo.excursionref.ExcursionRefQueries;
import com.example.demo.excursionref.PrefillSource;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code excursionref} module — the single place the booking module resolves a
 * reusable {@code BookingField} <em>definition</em> by id (code / type / label / placeholder / help / options /
 * prefill), needed when a transfer's global {@link com.example.demo.cart.internal.cart.domain.TransferBookingFieldsConfig
 * TransferBookingFieldsConfig} assigns admin-managed fields to every transfer. Wraps {@link ExcursionRefQueries},
 * confining the {@link BookingFieldType}/{@link PrefillSource} enums, and maps to a booking-owned {@link FieldDefInfo}
 * whose type is the shared {@link BookingFields.FieldType} — so no {@code excursionref} type leaks past this gateway.
 *
 * <p>The {@code excursionref} module is a public leaf (no dependency back on booking), so this new
 * {@code booking → excursionref} edge stays acyclic — the same reference tables the {@code catalog} gateway already
 * reads.
 */
@Component("cartExcursionRefGateway")
public class ExcursionRefGateway {

    private final ExcursionRefQueries references;

    ExcursionRefGateway(ExcursionRefQueries references) {
        this.references = references;
    }

    /** The full booking-field definition for {@code id}, or empty when it no longer resolves (e.g. deleted). */
    public Optional<FieldDefInfo> bookingField(UUID id) {
        return references.bookingField(id).map(ExcursionRefGateway::toFieldDef);
    }

    // ── mapping ───────────────────────────────────────────────────────────────────────────────────────────

    private static FieldDefInfo toFieldDef(BookingFieldView.Detail d) {
        return new FieldDefInfo(d.id(), d.code(), toFieldType(d.type()), d.label(), d.placeholder(), d.helpText(),
                d.selectOptions(), toPrefill(d.prefillSource()));
    }

    private static BookingFields.FieldType toFieldType(BookingFieldType type) {
        return type == null ? null : switch (type) {
            case TEXT -> BookingFields.FieldType.TEXT;
            case EMAIL -> BookingFields.FieldType.EMAIL;
            case TEL -> BookingFields.FieldType.TEL;
            case DATE -> BookingFields.FieldType.DATE;
            case SELECT -> BookingFields.FieldType.SELECT;
        };
    }

    private static Prefill toPrefill(PrefillSource source) {
        return switch (source == null ? PrefillSource.NONE : source) {
            case NONE -> Prefill.NONE;
            case CUSTOMER_FULL_NAME -> Prefill.CUSTOMER_FULL_NAME;
            case CUSTOMER_EMAIL -> Prefill.CUSTOMER_EMAIL;
            case CUSTOMER_PHONE -> Prefill.CUSTOMER_PHONE;
            case CUSTOMER_NATIONALITY -> Prefill.CUSTOMER_NATIONALITY;
            case CUSTOMER_BIRTHDATE -> Prefill.CUSTOMER_BIRTHDATE;
        };
    }

    // ── booking-owned DTO + enum ────────────────────────────────────────────────────────────────────────────

    /**
     * The booking module's own view of a reusable booking-field definition — the frozen input hints plus the prefill
     * source. {@code type} is the shared booking {@link BookingFields.FieldType}; {@code options} is non-empty only for
     * a {@link BookingFields.FieldType#SELECT} field.
     */
    public record FieldDefInfo(UUID id, String code, BookingFields.FieldType type, Translated<String> label,
            Translated<String> placeholder, Translated<String> helpText, List<String> options, Prefill prefill) {
    }

    /** Where a booking field's value is pre-filled from — booking's own copy of the excursionref prefill source. */
    public enum Prefill {
        NONE,
        CUSTOMER_FULL_NAME,
        CUSTOMER_EMAIL,
        CUSTOMER_PHONE,
        CUSTOMER_NATIONALITY,
        CUSTOMER_BIRTHDATE
    }
}
