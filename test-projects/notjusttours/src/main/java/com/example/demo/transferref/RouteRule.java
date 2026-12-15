package com.example.demo.transferref;

import com.example.demo.geography.LocationType;
import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * One applicability rule of a transfer review point: an exact {@code start → target} place-type pair, or —
 * when both sides are {@code null} — the <strong>general</strong> rule that matches every transfer.
 *
 * <p>Direction matters: {@code HOTEL → AIRPORT} (a departure transfer) and {@code AIRPORT → HOTEL} (an
 * arrival) are different rules. There are deliberately <strong>no one-sided wildcards</strong> — a rule sets
 * both places or neither. The record shape keeps that door open: relaxing the rule later needs no JSON
 * migration.
 *
 * <p>The canonical constructor deliberately does <em>not</em> validate. It is invoked by Jackson (request
 * bodies) and by Hibernate's JSON format mapper (row loads), where a throw would surface as an opaque
 * {@code 400 MALFORMED_REQUEST} — or make an existing row unloadable. Build validated rules with
 * {@link #of(LocationType, LocationType)}; check an incoming one with {@link #isWellFormed()}.
 */
public record RouteRule(LocationType start, LocationType target) {

    private static final RouteRule GENERAL = new RouteRule(null, null);

    /** The rule that matches every transfer, whatever its route. */
    public static RouteRule general() {
        return GENERAL;
    }

    /** A validated rule — both places or neither (the general rule). */
    public static RouteRule of(LocationType start, LocationType target) {
        if ((start == null) != (target == null)) {
            throw new IllegalArgumentException(
                    "a route rule needs both a start and a target place type, or neither (the general rule)");
        }
        return start == null ? GENERAL : new RouteRule(start, target);
    }

    /**
     * Whether this is the general rule (no places set) rather than an exact route.
     *
     * <p>{@code @JsonIgnore} on this and {@link #isWellFormed()}: Jackson would otherwise read them as
     * {@code general} / {@code wellFormed} properties and write them into the stored jsonb, where the
     * canonical constructor cannot take them back on read.
     */
    @JsonIgnore
    public boolean isGeneral() {
        return start == null && target == null;
    }

    /** Whether this rule is a legal shape: both places set, or neither. */
    @JsonIgnore
    public boolean isWellFormed() {
        return (start == null) == (target == null);
    }

    /**
     * The single matching implementation — reused by the aggregate ({@code TransferReviewPoint.appliesTo})
     * and by the read side ({@code TransferReviewPointView.appliesTo}). The general rule matches anything;
     * an exact rule matches only that direction. {@code null} arguments (an unknown leg route) therefore
     * match general rules only.
     */
    public boolean matches(LocationType start, LocationType target) {
        return isGeneral() || (this.start == start && this.target == target);
    }
}
