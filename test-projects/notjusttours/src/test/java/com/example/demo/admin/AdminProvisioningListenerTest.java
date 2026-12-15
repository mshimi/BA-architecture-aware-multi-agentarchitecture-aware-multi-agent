package com.example.demo.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.admin.internal.domain.admin.Admin;
import com.example.demo.admin.internal.domain.admin.AdminRepository;
import com.example.demo.admin.internal.domain.admin.AdminStatus;
import com.example.demo.iam.IamEvent;
import com.example.demo.iam.Role;
import com.example.demo.iam.SignupSource;
import com.example.demo.shared.inputs.Email;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.modulith.test.Scenario;

/**
 * Verifies the {@code admin} module keeps its records in step with {@code iam}'s events: an ADMIN registration
 * (the seeder, an invitation) provisions a record — with EVERY permission, the bootstrap rule — unless one already
 * exists; a role change to ADMIN outside the use cases gets an empty record; a role change away revokes; a deleted
 * account is erased. Customers get nothing.
 */
@ApplicationModuleTest(BootstrapMode.ALL_DEPENDENCIES)
class AdminProvisioningListenerTest {

    @Autowired AdminRepository admins;

    @Test
    void anAdminRegistrationProvisionsARecordWithEveryPermission(Scenario scenario) {
        UUID userId = UUID.randomUUID();

        scenario.publish(new IamEvent.UserRegistered(userId, new Email("boss@example.com"), "Boss", "Person",
                        Role.ADMIN, false, null, null, SignupSource.EMAIL))
                .andWaitForStateChange(() -> admins.findById(userId).orElse(null))
                .andVerify(admin -> {
                    assertThat(admin.isActive()).isTrue();
                    assertThat(admin.email()).isEqualTo("boss@example.com");
                    assertThat(admin.displayName()).isEqualTo("Boss Person");
                    assertThat(admin.permissions()).containsExactlyInAnyOrderElementsOf(AdminPermission.all());
                    assertThat(admin.createdBy()).isNull(); // the platform, not an admin
                });
    }

    /** The invite use case writes its record first — the event must not overwrite the curated set with everything. */
    @Test
    void anExistingRecordIsLeftAloneByTheRegistrationEvent(Scenario scenario) {
        UUID userId = UUID.randomUUID();
        admins.save(Admin.provision(userId, "grace@example.com", "Grace", Set.of(AdminPermission.MANAGE_CONTENT),
                UUID.randomUUID(), Instant.now()));

        scenario.publish(new IamEvent.UserRegistered(userId, new Email("grace@example.com"), "Grace", "Hopper",
                        Role.ADMIN, false, null, null, SignupSource.EMAIL))
                .andWaitForStateChange(() -> Boolean.TRUE)
                .andVerify(ignored -> assertThat(admins.findById(userId).orElseThrow().permissions())
                        .containsExactly(AdminPermission.MANAGE_CONTENT));
    }

    @Test
    void aCustomerRegistrationProvisionsNothing(Scenario scenario) {
        UUID userId = UUID.randomUUID();

        scenario.publish(new IamEvent.UserRegistered(userId, new Email("ada@example.com"), Role.CUSTOMER, true))
                .andWaitForStateChange(() -> Boolean.TRUE)
                .andVerify(ignored -> assertThat(admins.findById(userId)).isEmpty());
    }

    @Test
    void aRoleChangeAwayFromAdminRevokesTheRecord(Scenario scenario) {
        UUID userId = UUID.randomUUID();
        admins.save(Admin.provision(userId, "x@example.com", "X", Set.of(AdminPermission.MANAGE_ADMINS), null,
                Instant.now()));

        scenario.publish(new IamEvent.UserRoleChanged(userId, Role.CUSTOMER, null))
                .andWaitForStateChange(() -> admins.findById(userId)
                        .filter(admin -> admin.status() == AdminStatus.REVOKED).orElse(null))
                .andVerify(admin -> {
                    assertThat(admin.isActive()).isFalse();
                    assertThat(admin.revokedBy()).isNull();
                    assertThat(admin.permissions()).containsExactly(AdminPermission.MANAGE_ADMINS); // kept
                });
    }

    /** A promotion that bypassed the use case (an operator's SQL, a test) still shows up — with nothing granted. */
    @Test
    void aRoleChangeToAdminWithoutARecordProvisionsAnEmptyOne(Scenario scenario) {
        UUID userId = UUID.randomUUID();

        scenario.publish(new IamEvent.UserRoleChanged(userId, Role.ADMIN, null))
                .andWaitForStateChange(() -> admins.findById(userId).orElse(null))
                .andVerify(admin -> {
                    assertThat(admin.isActive()).isTrue();
                    assertThat(admin.permissions()).isEmpty();
                });
    }

    @Test
    void aDeletedAccountIsErased(Scenario scenario) {
        UUID userId = UUID.randomUUID();
        admins.save(Admin.provision(userId, "gone@example.com", "Gone", Set.of(AdminPermission.MANAGE_CREDITS), null,
                Instant.now()));

        scenario.publish(new IamEvent.UserDeleted(userId, Instant.now()))
                .andWaitForStateChange(() -> admins.findById(userId)
                        .filter(admin -> admin.email() == null).orElse(null))
                .andVerify(admin -> {
                    assertThat(admin.displayName()).isNull();
                    assertThat(admin.status()).isEqualTo(AdminStatus.REVOKED);
                });
    }
}
