package com.example.demo.credit.internal.domain;

import com.example.demo.shared.domain.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One thing that happened to the <em>account</em> — a freeze, or its lifting.
 *
 * <p>Deliberately not a {@link CreditMovement}. A movement names a lot and moves money; a freeze names no
 * lot and moves none — its legal row shape simply does not exist in the ledger ({@code lot_id} is NOT NULL
 * there, and the database checks the kind column against the money-moving kinds). Widening the ledger to
 * admit a lotless, moneyless row would cost every reader its two best invariants to record an act that
 * belongs to the account anyway.
 *
 * <p>Append-only, like the ledger: no setters, static factories only. A wrong entry is answered by the next
 * entry, never edited. Before this table the only record of a freeze was a log line — the status said
 * <em>that</em> the account was frozen, and nothing said who, when, or why.
 */
@Entity
@Table(name = "customer_credit_account_events", indexes = {
        @Index(name = "idx_credit_account_events_account", columnList = "account_id, occurred_at")})
public class CreditAccountEvent {

    /** What happened — the account-level acts, disjoint from the ledger's money-moving kinds. */
    public enum Kind {

        /** The account was frozen — spending, holding and cashing out refuse from this moment. */
        BLOCK,

        /** The freeze was lifted — and goodwill expiry dates were pushed out by the frozen span. */
        UNBLOCK
    }

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 32)
    private Kind kind;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    /** Who did it — always a person; the system never freezes an account on its own. */
    @Column(name = "acted_by")
    private UUID actedBy;

    /** Why. On an UNBLOCK this also records what the freeze came to — the span, and the dates it moved. */
    @Column(name = "reason", length = 500)
    private String reason;

    protected CreditAccountEvent() {
    }

    private CreditAccountEvent(UUID accountId, Kind kind, Instant occurredAt, UUID actedBy, String reason) {
        this.id = Ids.newId();
        this.accountId = Objects.requireNonNull(accountId, "an account event names its account");
        this.kind = Objects.requireNonNull(kind, "an account event has a kind");
        this.occurredAt = Objects.requireNonNull(occurredAt, "an account event happens at a moment");
        this.actedBy = actedBy;
        this.reason = truncated(reason);
    }

    public static CreditAccountEvent blocked(UUID accountId, Instant at, UUID by, String reason) {
        return new CreditAccountEvent(accountId, Kind.BLOCK, at, by, reason);
    }

    public static CreditAccountEvent unblocked(UUID accountId, Instant at, UUID by, String reason) {
        return new CreditAccountEvent(accountId, Kind.UNBLOCK, at, by, reason);
    }

    // ── reads ────────────────────────────────────────────────────────────────────────────────

    public UUID id() {
        return id;
    }

    public UUID accountId() {
        return accountId;
    }

    public Kind kind() {
        return kind;
    }

    public Instant occurredAt() {
        return occurredAt;
    }

    public UUID actedBy() {
        return actedBy;
    }

    public String reason() {
        return reason;
    }

    /** The column is finite and an operator's note is not — better a clipped reason than a lost event. */
    private static String truncated(String reason) {
        if (reason == null || reason.isBlank()) {
            return null;
        }
        String trimmed = reason.trim();
        return trimmed.length() <= 500 ? trimmed : trimmed.substring(0, 500);
    }
}
