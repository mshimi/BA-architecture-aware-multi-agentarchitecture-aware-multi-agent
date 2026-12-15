package com.example.demo.fulfilment.internal.domain.service;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.List;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Who is travelling — the number of adults, and one age per child. The age is what prices a child and what
 * decides whether they may come at all; a count would throw that away.
 */
@Embeddable
public class Party {

    /** How many adults are travelling. */
    @Column(name = "adults")
    private int adults;

    /** One entry per child, giving that child's age. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "child_ages")
    private List<Integer> childAges;

    // ── the read surface ─────────────────────────────────────────────────────────────────────

    /** How many adults are travelling. */
    public int adults() {
        return adults;
    }

    /** One age per child, unmodifiable. */
    public List<Integer> childAges() {
        return childAges == null ? List.of() : List.copyOf(childAges);
    }

    /** How many travellers in all — the number of per-traveller answer slots. */
    public int size() {
        return adults + (childAges == null ? 0 : childAges.size());
    }

    public static Party of(int adults, List<Integer> childAges) {
        Party party = new Party();
        party.adults = adults;
        party.childAges = childAges == null ? List.of() : List.copyOf(childAges);
        return party;
    }
}
