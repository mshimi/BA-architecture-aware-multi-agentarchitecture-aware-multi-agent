package com.example.demo.cart.internal.cart.domain;

import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;

/**
 * When an {@link ExcursionCartItem}'s excursion departs — the service {@code date}, the chosen {@code timeSlot}
 * (an {@code HH:mm} slot label) and the {@code zoneId} those two are wall time in. An {@link Embeddable} value
 * object whose columns are named by the embedding entity, the same value-object design as {@code Party} and
 * {@code State}.
 *
 * <p>The zone is frozen here, from the quote, rather than looked up from the excursion later: it is what turns
 * "09:00" into a moment, and every deadline the resulting booking measures is counted back from that moment. An
 * excursion that changes city or gains an override after this item was priced must not move it.
 */
@Embeddable
public class Departure implements Serializable {

    private LocalDate date;
    private String timeSlot;

    /**
     * The IANA zone the date + slot are wall time in.
     *
     * <p>Nullable in the column, never null in practice for anything priced after this field existed: items
     * already in a cart when it shipped have no zone and read as the business's own, which is exactly what they
     * were priced on. {@link #zoneId()} does that substitution so no caller has to remember.
     */
    @jakarta.persistence.Column(length = 64)
    private String zoneId;

    protected Departure() {
        // for JPA
    }

    private Departure(LocalDate date, String timeSlot, String zoneId) {
        this.date = Objects.requireNonNull(date, "date must not be null");
        this.timeSlot = Objects.requireNonNull(timeSlot, "timeSlot must not be null");
        this.zoneId = zoneId;
    }

    public static Departure of(LocalDate date, String timeSlot, String zoneId) {
        return new Departure(date, timeSlot, zoneId);
    }

    public LocalDate date() {
        return date;
    }

    public String timeSlot() {
        return timeSlot;
    }

    /** The zone the date + slot are wall time in; the business's own for items priced before zones existed. */
    public String zoneId() {
        return zoneId == null ? com.example.demo.shared.domain.time.BusinessTime.ZONE_ID : zoneId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Departure other)) {
            return false;
        }
        return Objects.equals(date, other.date) && Objects.equals(timeSlot, other.timeSlot)
                && Objects.equals(zoneId, other.zoneId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(date, timeSlot, zoneId);
    }
}
