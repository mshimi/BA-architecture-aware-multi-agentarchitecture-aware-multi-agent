package com.example.demo.fulfilment.internal.domain.excursion;

import com.example.demo.shared.domain.i18n.Translated;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Where the customer is told to be — <strong>as it stands now</strong>.
 *
 * <p>There are deliberately two meeting points on an excursion booking, and they answer different questions.
 * The one inside {@link ExcursionSnapshot} is what the customer was <em>shown when they bought it</em>: frozen
 * with the rest of the snapshot, never edited, the record of what was promised. This one is <em>where to
 * actually go</em>.
 *
 * <p>They start identical and diverge only when somebody moves it — and it does move: the pier closes for
 * works, the coach can no longer reach the old square, the operator changes where the group forms. With only
 * the frozen copy there were two bad options: edit the snapshot and lose what was promised, or leave the
 * booking telling the customer to stand somewhere they cannot.
 *
 * <p>Meaningless to a customer who bought a pickup. They are collected from their hotel; the meeting point is
 * where everybody else converges.
 */
@Embeddable
public record MeetingPoint(

        /** How to find it, in the customer's own language. */
        @JdbcTypeCode(SqlTypes.JSON)
        @Column(name = "meeting_point_description")
        Translated<String> description,

        /** The address as it would be typed into a map. */
        @Column(name = "meeting_point_address", length = 500)
        String address) {

    public static MeetingPoint of(Translated<String> description, String address) {
        return new MeetingPoint(description, address);
    }

    /** Whether it says anything at all — a trip minted while the excursion was not live has neither half. */
    public boolean isEmpty() {
        return (description == null || description.raw().isEmpty()) && (address == null || address.isBlank());
    }
}
