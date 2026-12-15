package com.example.demo.catalog;

import com.example.demo.catalog.internal.domain.excursion.transfer.AreaTransfer;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicy;
import com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.content.ExcursionContent;
import com.example.demo.catalog.internal.domain.excursion.publication.ExcursionStatus;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.shared.domain.money.Currency;
import java.time.Instant;
import java.util.UUID;

/**
 * Domain events emitted by the {@link com.example.demo.catalog.internal.domain.excursion.Excursion Excursion}
 * aggregate. Part of the {@code catalog} module's public API (module root, not {@code internal}) so listeners
 * may react via {@code @ApplicationModuleListener} / {@code @EventListener}.
 *
 * <p>So far it covers the assignment of per-area transfer rules. These drive the event-fed
 * {@link com.example.demo.catalog.internal.domain.logs.areatransfers.AreaTransferLogEntry AreaTransferLogEntry}
 * history: {@link AreaTransferAssigned} carries the rule so the log can snapshot it, and
 * {@link AreaTransferUnassigned} carries the rule's id so the matching log entry can be deactivated.
 *
 * <p>Sealed: the set of excursion events is closed, so consumers can exhaustively {@code switch} over them.
 */
public sealed interface ExcursionEvent
        permits ExcursionEvent.ExcursionRegistered,
                ExcursionEvent.AreaTransferAssigned,
                ExcursionEvent.AreaTransferUnassigned,
                ExcursionEvent.TransferRequirementChanged,
                ExcursionEvent.ConfirmationModeChanged,
                ExcursionEvent.ContentChanged,
                ExcursionEvent.ExcursionStateChanged,
                ExcursionEvent.ExcursionTypeChanged,
                ExcursionEvent.ExcursionCurrencyChanged,
                ExcursionEvent.ExcursionPublished,
                ExcursionEvent.ExcursionUnpublished,
                ExcursionEvent.CancellationPolicyAssigned,
                ExcursionEvent.CancellationPolicyUnassigned,
                ExcursionEvent.ChildrenPolicyAssigned,
                ExcursionEvent.ChildrenPolicyUnassigned {

    /** The excursion the event concerns. */
    UUID excursionId();

    /** When the event occurred. */
    Instant occurredAt();

    // ═══════════════════════════════════════════════════════════════════════════════════════════════
    // Lifecycle
    // ═══════════════════════════════════════════════════════════════════════════════════════════════

    /** A new excursion was registered (created); it starts in {@code DRAFT}. */
    record ExcursionRegistered(UUID excursionId, Instant occurredAt) implements ExcursionEvent {
        public ExcursionRegistered(UUID excursionId) {
            this(excursionId, Instant.now());
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════════════════════════
    // Transfer policy
    // ═══════════════════════════════════════════════════════════════════════════════════════════════

    /** A transfer rule was assigned to the excursion (carries the rule so history can snapshot it). */
    record AreaTransferAssigned(UUID excursionId, AreaTransfer transfer, Instant occurredAt)
            implements ExcursionEvent {
        public AreaTransferAssigned(UUID excursionId, AreaTransfer transfer) {
            this(excursionId, transfer, Instant.now());
        }
    }

    /** A transfer rule was unassigned from the excursion (carries the rule id to deactivate its history). */
    record AreaTransferUnassigned(UUID excursionId, UUID transferId, Instant occurredAt)
            implements ExcursionEvent {
        public AreaTransferUnassigned(UUID excursionId, UUID transferId) {
            this(excursionId, transferId, Instant.now());
        }
    }

    /** The excursion's transfer requirement changed (e.g. {@code OPTIONAL → REQUIRED}); carries the previous value. */
    record TransferRequirementChanged(
            UUID excursionId, TransferRequirement previousRequirement, TransferRequirement requirement,
            Instant occurredAt)
            implements ExcursionEvent {
        public TransferRequirementChanged(
                UUID excursionId, TransferRequirement previousRequirement, TransferRequirement requirement) {
            this(excursionId, previousRequirement, requirement, Instant.now());
        }
    }

    /**
     * The excursion's confirmation mode changed (ON-REQUEST feature) — e.g. {@code INSTANT → ON_REQUEST}.
     * Drives the live-card fact refresh; cart items already frozen keep the mode they were sold under.
     */
    record ConfirmationModeChanged(
            UUID excursionId, ConfirmationMode previousMode, ConfirmationMode mode, Instant occurredAt)
            implements ExcursionEvent {
        public ConfirmationModeChanged(UUID excursionId, ConfirmationMode previousMode, ConfirmationMode mode) {
            this(excursionId, previousMode, mode, Instant.now());
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════════════════════════
    // Content
    // ═══════════════════════════════════════════════════════════════════════════════════════════════

    /** The excursion's editorial content changed; carries the full new snapshot so history can record a version. */
    record ContentChanged(UUID excursionId, ExcursionContent content, Instant occurredAt)
            implements ExcursionEvent {
        public ContentChanged(UUID excursionId, ExcursionContent content) {
            this(excursionId, content, Instant.now());
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════════════════════════
    // Publication lifecycle
    // ═══════════════════════════════════════════════════════════════════════════════════════════════

    /** The excursion moved to a new lifecycle status via submit / reject (carries the new status). */
    record ExcursionStateChanged(UUID excursionId, ExcursionStatus status, Instant occurredAt)
            implements ExcursionEvent {
        public ExcursionStateChanged(UUID excursionId, ExcursionStatus status) {
            this(excursionId, status, Instant.now());
        }
    }

    /** The excursion was published (went live), recording who published it. */
    record ExcursionPublished(UUID excursionId, String publishedBy, Instant occurredAt) implements ExcursionEvent {
        public ExcursionPublished(UUID excursionId, String publishedBy) {
            this(excursionId, publishedBy, Instant.now());
        }
    }

    /**
     * The excursion was taken down (unpublished). A manual takedown carries a {@code null} reason and no
     * {@code missing} codes; an automatic demotion (a published excursion that lost a publish requirement) carries
     * the reason and the {@link com.example.demo.catalog.internal.domain.excursion.publication.PublishRequirement}
     * codes that were missing.
     */
    record ExcursionUnpublished(UUID excursionId, String reason, java.util.List<String> missing, Instant occurredAt)
            implements ExcursionEvent {
        public ExcursionUnpublished(UUID excursionId) {
            this(excursionId, null, java.util.List.of(), Instant.now());
        }

        public ExcursionUnpublished(UUID excursionId, String reason, java.util.List<String> missing) {
            this(excursionId, reason, java.util.List.copyOf(missing), Instant.now());
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════════════════════════
    // Classification
    // ═══════════════════════════════════════════════════════════════════════════════════════════════

    /** The excursion's {@link ExcursionType} changed (carries the previous value); price rules should cascade. */
    record ExcursionTypeChanged(UUID excursionId, ExcursionType previousType, ExcursionType type, Instant occurredAt)
            implements ExcursionEvent {
        public ExcursionTypeChanged(UUID excursionId, ExcursionType previousType, ExcursionType type) {
            this(excursionId, previousType, type, Instant.now());
        }
    }

    /**
     * The excursion's cost {@link Currency} changed (carries the previous value). Every monetary value on the
     * excursion was denominated in the old currency, so the commercials cascade retires all price rules and
     * withdraws all offers — the aggregate itself already cleared its transfer area rules synchronously.
     */
    record ExcursionCurrencyChanged(UUID excursionId, Currency previousCurrency, Currency currency, Instant occurredAt)
            implements ExcursionEvent {
        public ExcursionCurrencyChanged(UUID excursionId, Currency previousCurrency, Currency currency) {
            this(excursionId, previousCurrency, currency, Instant.now());
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════════════════════════
    // Policies
    // ═══════════════════════════════════════════════════════════════════════════════════════════════

    /** A cancellation policy was assigned (carries the whole policy so the history log can snapshot it). */
    record CancellationPolicyAssigned(UUID excursionId, CancellationPolicy policy, Instant occurredAt)
            implements ExcursionEvent {
        public CancellationPolicyAssigned(UUID excursionId, CancellationPolicy policy) {
            this(excursionId, policy, Instant.now());
        }
    }

    /** A cancellation policy was removed (carries the policy id). */
    record CancellationPolicyUnassigned(UUID excursionId, UUID policyId, Instant occurredAt) implements ExcursionEvent {
        public CancellationPolicyUnassigned(UUID excursionId, UUID policyId) {
            this(excursionId, policyId, Instant.now());
        }
    }

    /** A children policy was assigned (carries the whole policy so the history log can snapshot it). */
    record ChildrenPolicyAssigned(UUID excursionId, ChildrenPolicy policy, Instant occurredAt)
            implements ExcursionEvent {
        public ChildrenPolicyAssigned(UUID excursionId, ChildrenPolicy policy) {
            this(excursionId, policy, Instant.now());
        }
    }

    /** A children policy was removed (carries the policy id). */
    record ChildrenPolicyUnassigned(UUID excursionId, UUID policyId, Instant occurredAt) implements ExcursionEvent {
        public ChildrenPolicyUnassigned(UUID excursionId, UUID policyId) {
            this(excursionId, policyId, Instant.now());
        }
    }
}