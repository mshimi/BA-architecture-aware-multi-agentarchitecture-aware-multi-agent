package com.example.demo.iam.internal.domain.user;

import com.example.demo.iam.SignupSource;

/**
 * Lifecycle state of a {@link User} account — one explicit state machine that collapses the Go model's
 * separate flags ({@code EmailVerified}, {@code IsActive}, {@code DeletedAt}) into a single value, so
 * the "can this user sign in?" question and the allowed transitions live in one place.
 *
 * <p>Login gating: only {@link #ACTIVE} may authenticate. The two kinds of removal are kept distinct —
 * a user erasing their own account is {@link #DELETED} (terminal), whereas an administrator removing an
 * account is {@link #SUSPENDED} (reversible: an admin can reinstate it or purge it to {@link #DELETED}).
 *
 * <p>Transitions:
 * <pre>
 *   PENDING_VERIFICATION ──verify──▶ ACTIVE
 *   ACTIVE               ──deactivate──▶ DEACTIVATED
 *   DEACTIVATED          ──reactivate──▶ ACTIVE
 *   {PENDING,ACTIVE,DEACTIVATED} ──suspend──▶ SUSPENDED   (admin removal)
 *   SUSPENDED            ──reinstate──▶ ACTIVE
 *   {PENDING,ACTIVE,DEACTIVATED,SUSPENDED} ──delete──▶ DELETED   (terminal)
 * </pre>
 */
public enum UserState {

    /** Registered with email + password but the address is not confirmed yet — cannot sign in. */
    PENDING_VERIFICATION,

    /** Verified and enabled — full access. (OAuth signups start here: the provider vouches for the email.) */
    ACTIVE,

    /** Temporarily disabled — cannot sign in, but may be reactivated. */
    DEACTIVATED,

    /**
     * Removed by an administrator ("deleted by an admin") — cannot sign in. Reversible: an admin can
     * reinstate it ({@link #ACTIVE}) or purge it permanently ({@link #DELETED}).
     */
    SUSPENDED,

    /** Soft-deleted by the user themselves — terminal; cannot sign in and cannot be reinstated. */
    DELETED;

    /**
     * The state a brand-new signup starts in: OAuth providers vouch for the email so those are
     * {@link #ACTIVE} immediately, while email signups must confirm first ({@link #PENDING_VERIFICATION}).
     */
    public static UserState initialFor(SignupSource source) {
        return source == SignupSource.EMAIL ? PENDING_VERIFICATION : ACTIVE;
    }

    /** Whether a user in this state is allowed to sign in. Only {@link #ACTIVE} is. */
    public boolean canAuthenticate() {
        return this == ACTIVE;
    }

    public boolean isActive() {
        return this == ACTIVE;
    }

    public boolean isPendingVerification() {
        return this == PENDING_VERIFICATION;
    }

    public boolean isDeactivated() {
        return this == DEACTIVATED;
    }

    public boolean isSuspended() {
        return this == SUSPENDED;
    }

    public boolean isDeleted() {
        return this == DELETED;
    }

    /** A terminal state can never transition to another. */
    public boolean isTerminal() {
        return this == DELETED;
    }

    /** Whether moving from this state to {@code target} is a legal transition (a no-op move is not). */
    public boolean canTransitionTo(UserState target) {
        if (target == null || target == this) {
            return false;
        }
        return switch (this) {
            case PENDING_VERIFICATION -> target == ACTIVE || target == SUSPENDED || target == DELETED;
            case ACTIVE -> target == DEACTIVATED || target == SUSPENDED || target == DELETED;
            case DEACTIVATED -> target == ACTIVE || target == SUSPENDED || target == DELETED;
            case SUSPENDED -> target == ACTIVE || target == DELETED;
            case DELETED -> false;
        };
    }

    /**
     * Returns {@code target} if the transition is legal, otherwise throws — so the aggregate can flip
     * state without re-checking the rules.
     *
     * @throws IllegalStateException if {@link #canTransitionTo(UserState)} is {@code false}
     */
    public UserState transitionTo(UserState target) {
        if (!canTransitionTo(target)) {
            throw new IllegalStateException("illegal user-state transition: " + this + " -> " + target);
        }
        return target;
    }

    /** Confirm a pending email address: {@link #PENDING_VERIFICATION} → {@link #ACTIVE}. */
    public UserState verifyEmail() {
        return transitionFrom(PENDING_VERIFICATION, ACTIVE, "verifyEmail");
    }

    /** Temporarily disable an account: {@link #ACTIVE} → {@link #DEACTIVATED}. */
    public UserState deactivate() {
        return transitionTo(DEACTIVATED);
    }

    /** Re-enable a disabled account: {@link #DEACTIVATED} → {@link #ACTIVE}. */
    public UserState reactivate() {
        return transitionFrom(DEACTIVATED, ACTIVE, "reactivate");
    }

    /** Admin removal: any non-deleted state → {@link #SUSPENDED}. */
    public UserState suspend() {
        return transitionTo(SUSPENDED);
    }

    /** Admin reinstatement: {@link #SUSPENDED} → {@link #ACTIVE}. */
    public UserState reinstate() {
        return transitionFrom(SUSPENDED, ACTIVE, "reinstate");
    }

    /** Permanent soft-delete: any non-deleted state → {@link #DELETED} (terminal). */
    public UserState delete() {
        return transitionTo(DELETED);
    }

    /**
     * Like {@link #transitionTo(UserState)} but additionally pins the operation's documented source state,
     * so a named operation can never ride a <em>different</em> legal edge to the same target — e.g. an
     * email-verification link must not lift a suspension via the {@code SUSPENDED → ACTIVE} reinstate edge.
     *
     * @throws IllegalStateException if this is not {@code requiredSource} or the edge is illegal
     */
    private UserState transitionFrom(UserState requiredSource, UserState target, String operation) {
        if (this != requiredSource) {
            throw new IllegalStateException(
                    operation + " requires " + requiredSource + " but the account is " + this);
        }
        return transitionTo(target);
    }
}