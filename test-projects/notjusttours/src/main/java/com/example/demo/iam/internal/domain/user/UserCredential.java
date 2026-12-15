package com.example.demo.iam.internal.domain.user;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * One way into an account — a row of {@code user_credentials}, carrying a {@link Credential} value plus
 * when it was linked ({@code null} for the credential the account was born with; a real instant only for
 * later links). Owned by {@link User} through {@link Credentials}; nothing else writes this table.
 *
 * <p>Uniqueness lives on the table, where it can span users: one account per provider identity
 * ({@code (signup_source, provider_user_id)} — NULL subjects, i.e. password rows, never collide), and one
 * credential per provider per account ({@code (user_id, signup_source)}).
 */
@Entity
@Table(name = "user_credentials",
        uniqueConstraints = {
                @jakarta.persistence.UniqueConstraint(name = "ux_user_credentials_identity",
                        columnNames = {"signup_source", "provider_user_id"}),
                @jakarta.persistence.UniqueConstraint(name = "ux_user_credentials_per_provider",
                        columnNames = {"user_id", "signup_source"})},
        indexes = @jakarta.persistence.Index(name = "idx_user_credentials_user", columnList = "user_id"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserCredential {

    @Id
    private UUID id;

    /** The owning account — the {@code mappedBy} side that makes orphan removal actually delete rows. */
    @jakarta.persistence.ManyToOne(fetch = jakarta.persistence.FetchType.LAZY, optional = false)
    @jakarta.persistence.JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Embedded
    private Credential credential;

    /** When this way in was added — {@code null} for the credential the account was created with. */
    @Column(name = "linked_at")
    private Instant linkedAt;

    static UserCredential of(User user, Credential credential, Instant linkedAt) {
        UserCredential row = new UserCredential();
        row.id = UUID.randomUUID();
        row.user = user;
        row.credential = credential;
        row.linkedAt = linkedAt;
        return row;
    }

    public UUID id() {
        return id;
    }

    public Credential credential() {
        return credential;
    }

    public Instant linkedAt() {
        return linkedAt;
    }

    /** Swap the value in place — the password-change path; identity (id, linkedAt) stays. */
    void replaceValue(Credential replacement) {
        this.credential = replacement;
    }
}
