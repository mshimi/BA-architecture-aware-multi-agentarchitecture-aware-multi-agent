package com.example.demo.cart;

import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The travelling party for a {@link CartItem}: the number of {@code adults} and the {@code children}'s ages (one
 * entry per child), the ages persisted as a single JSON(B) document. An {@link Embeddable} value object whose JSON
 * type mapping lives here while its columns (names) are declared by the embedding entity — the same value-object
 * design as the catalog {@code Excursion}'s embedded VOs (e.g. {@code Media}).
 */
@Embeddable
public class Party implements Serializable {

    /** Number of adults in the party. */
    private int adults;

    /** The children's ages (one entry per child), persisted as a JSON array. */
    @JdbcTypeCode(SqlTypes.JSON)
    private List<Integer> children = new ArrayList<>();

    protected Party() {
        // for JPA
    }

    private Party(int adults, List<Integer> children) {
        this.adults = adults;
        this.children = children == null ? new ArrayList<>() : new ArrayList<>(children);
    }

    /** Build a party of {@code adults} plus the given children's ages ({@code null} = no children). */
    public static Party of(int adults, List<Integer> children) {
        return new Party(adults, children);
    }

    /** The total party size — the adults plus one per child. */
    public int pax() {
        return adults + children.size();
    }

    public int adults() {
        return adults;
    }

    public List<Integer> children() {
        return List.copyOf(children);
    }

    /**
     * This party with {@code other} peeled off — validates {@code other} is a contained subset (enough adults, and
     * each child age present). Used to compute the remainder when a booking is split.
     */
    public Party minus(Party other) {
        if (other.adults > this.adults) {
            throw new IllegalArgumentException("cannot remove more adults than the party has");
        }
        List<Integer> remaining = new ArrayList<>(this.children);
        for (Integer age : other.children) {
            if (!remaining.remove(age)) {
                throw new IllegalArgumentException("child age " + age + " is not in the party");
            }
        }
        return new Party(this.adults - other.adults, remaining);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Party other)) {
            return false;
        }
        return adults == other.adults && children.equals(other.children);
    }

    @Override
    public int hashCode() {
        return Objects.hash(adults, children);
    }
}
