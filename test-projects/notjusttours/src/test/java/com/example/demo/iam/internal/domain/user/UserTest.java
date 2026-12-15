package com.example.demo.iam.internal.domain.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.demo.iam.IamEvent;
import com.example.demo.iam.Role;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Unit tests for the {@link User} aggregate's lifecycle behaviour.
 */
class UserTest {

    @Test
    void deleteTombstonesTheEmailSoTheAddressCanBeReused() {
        User user = User.registerWithEmail(new Email("ada@example.com"), new UserName("Ada", "Lovelace"), "hash");
        UUID id = user.id();

        user.delete(java.time.Instant.now());

        assertThat(user.canAuthenticate()).isFalse();
        String email = user.email().value();
        assertThat(email)
                .startsWith("deleted-" + id + "-")  // unique via the user id
                .contains("ada@example.com")          // original kept for audit
                .isNotEqualTo("ada@example.com");     // original address is freed
    }

    /**
     * An invited admin is live (ACTIVE, ADMIN) but has no password until they set one — nobody knows it, which is
     * the whole point of inviting rather than handing over credentials. The registration event says ADMIN with the
     * names on it, so the admin module's listener can copy them.
     */
    @Test
    void inviteAdminIsActiveWithNoUsablePasswordAndAnnouncesItselfWithNames() {
        User user = User.inviteAdmin(new Email("boss@example.com"), new UserName("Grace", "Hopper"));

        assertThat(user.role()).isEqualTo(Role.ADMIN);
        assertThat(user.canAuthenticate()).isTrue();          // the STATE is fine; only the password is missing
        assertThat(user.passwordCredential().orElseThrow().passwordHash()).isNull();
        IamEvent.UserRegistered registered = lastOf(user, IamEvent.UserRegistered.class);
        assertThat(registered.role()).isEqualTo(Role.ADMIN);
        assertThat(registered.requiresVerification()).isFalse();
        assertThat(registered.firstName()).isEqualTo("Grace");
        assertThat(registered.lastName()).isEqualTo("Hopper");
        assertThat(registered.email().value()).isEqualTo("boss@example.com");
    }

    @Test
    void demoteToCustomerIsTheMirrorOfMakeAdmin() {
        User user = User.registerWithEmail(new Email("ada@example.com"), new UserName("Ada", "Lovelace"), "hash");
        user.makeAdmin();
        assertThat(user.role()).isEqualTo(Role.ADMIN);

        user.demoteToCustomer();

        assertThat(user.role()).isEqualTo(Role.CUSTOMER);
        IamEvent.UserRoleChanged changed = lastOf(user, IamEvent.UserRoleChanged.class);
        assertThat(changed.newRole()).isEqualTo(Role.CUSTOMER);
        assertThat(changed.supplierId()).isNull();
        // and a plain customer has nothing to be demoted from
        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(user::demoteToCustomer);
    }

    @SuppressWarnings("unchecked")
    private static Collection<Object> events(User user) {
        try {
            Method m = AbstractAggregateRoot.class.getDeclaredMethod("domainEvents");
            m.setAccessible(true);
            return (Collection<Object>) m.invoke(user);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static <T> T lastOf(User user, Class<T> type) {
        return events(user).stream().filter(type::isInstance).map(type::cast)
                .reduce((first, second) -> second)
                .orElseThrow(() -> new AssertionError("no " + type.getSimpleName() + " registered"));
    }
}
