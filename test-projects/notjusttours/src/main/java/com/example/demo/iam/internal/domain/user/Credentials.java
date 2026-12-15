package com.example.demo.iam.internal.domain.user;

import com.example.demo.iam.SignupSource;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Every way into one account — the domain surface over the {@link User} aggregate's
 * {@code user_credentials} collection. Rules this class owns: at most one credential per provider (the
 * EMAIL "provider" included, so at most one password), and the last way in cannot be removed — an account
 * nobody can enter is not a safety property, it is a lockout.
 *
 * <p>NOT an {@code @Embeddable}: Hibernate does not honour {@code orphanRemoval} on a collection owned
 * through an embedded component (removals vanish in memory and never reach the database — found the hard
 * way), so the mapped collection lives directly on {@code User} and this wrapper works on that live list.
 *
 * <p>Why a child table and not the once-wished "embedded JSONB": lookup by provider subject is the login
 * hot path, cross-user uniqueness is load-bearing, and {@code @Embeddable}+JSON bypasses the Jackson
 * format mapper — the recorded pitfall. See {@code docs/features/account-linking.md} §1a.
 */
public class Credentials {

    /** The aggregate's own mapped list — mutations here are mutations of the persistent collection. */
    private final List<UserCredential> items;
    private final User owner;

    Credentials(User owner, List<UserCredential> items) {
        this.owner = owner;
        this.items = items;
    }

    public List<UserCredential> all() {
        return List.copyOf(items);
    }

    Optional<UserCredential> bySource(SignupSource source) {
        return items.stream().filter(item -> item.credential().source() == source).findFirst();
    }

    /** The EMAIL credential, if the account has one — its hash may still be null (an invited admin). */
    public Optional<Credential> password() {
        return bySource(SignupSource.EMAIL).map(UserCredential::credential);
    }

    /** Whether an EMAIL credential exists at all — the "is this a password account" question. */
    public boolean hasPassword() {
        return bySource(SignupSource.EMAIL).isPresent();
    }

    /** Replace the EMAIL credential's hash in place. @throws IllegalStateException without one. */
    void replacePasswordHash(String newPasswordHash) {
        UserCredential row = bySource(SignupSource.EMAIL)
                .orElseThrow(() -> new IllegalStateException(
                        "only email-password accounts have a password to change"));
        row.replaceValue(row.credential().withPasswordHash(newPasswordHash));
    }

    /** Add a way in. @return false when this provider is already on the account (nothing added). */
    boolean link(Credential credential, Instant now) {
        if (bySource(credential.source()).isPresent()) {
            return false;
        }
        items.add(UserCredential.of(owner, credential, now));
        return true;
    }

    /**
     * Remove a provider's way in. @return false when the account holds no such credential.
     * @throws IllegalStateException when it is the last one — the lockout guard.
     */
    boolean unlink(SignupSource source) {
        Optional<UserCredential> row = bySource(source);
        if (row.isEmpty()) {
            return false;
        }
        if (items.size() == 1) {
            throw new IllegalStateException("the last sign-in method cannot be removed");
        }
        items.remove(row.get());
        return true;
    }

    /** Erasure: drop every row. The account can neither authenticate nor identify anyone afterwards. */
    void scrub() {
        items.clear();
    }
}
