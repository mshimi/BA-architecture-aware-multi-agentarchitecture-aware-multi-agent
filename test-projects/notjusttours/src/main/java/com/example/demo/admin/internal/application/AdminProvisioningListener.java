package com.example.demo.admin.internal.application;

import com.example.demo.admin.AdminPermission;
import com.example.demo.admin.internal.domain.admin.Admin;
import com.example.demo.admin.internal.domain.admin.AdminRepository;
import com.example.demo.iam.IamEvent;
import com.example.demo.iam.Role;
import com.example.demo.iam.UserDirectory;
import java.time.Clock;
import java.util.Optional;
import java.util.Set;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Keeps the admin records in step with what {@code iam} says about accounts — the safety net behind the use
 * cases, and the only writer for the paths that never go through them.
 *
 * <p>The mirror image of the {@code customer} module's registration listener: {@code iam} stays the source of
 * truth, this module keeps a copy keyed by the user id, and every handler is idempotent (a redelivered event
 * finds its work already done). Three facts are reacted to:
 * <ul>
 *   <li><strong>an ADMIN account registered</strong> — the bootstrap seeder, or an invitation. A record that does
 *       not exist yet is provisioned with <em>every</em> permission: this is the trusted bootstrap path, where
 *       role-only authorization already meant full power, and it is what guarantees a {@code MANAGE_ADMINS} holder
 *       exists at all. An invitation has already written its record (with the curated set) before the event
 *       arrives, so this leaves it alone.</li>
 *   <li><strong>a role change</strong> — to ADMIN: a promotion outside the use case (a test, an operator's SQL) gets
 *       a record with no permissions, so it shows in the list and can be granted some; away from ADMIN: an active
 *       record is revoked, so the list never shows staff who no longer are.</li>
 *   <li><strong>a deleted account</strong> — the personal-data copies are erased and the access, if it stood, ends.</li>
 * </ul>
 * Reacts asynchronously in its own transaction after the iam change commits.
 */
@Component
class AdminProvisioningListener {

    private final AdminRepository admins;
    private final UserDirectory users;
    private final Clock clock;

    AdminProvisioningListener(AdminRepository admins, UserDirectory users, Clock clock) {
        this.admins = admins;
        this.users = users;
        this.clock = clock;
    }

    @ApplicationModuleListener
    void on(IamEvent.UserRegistered event) {
        if (event.role() != Role.ADMIN || admins.findById(event.userId()).isPresent()) {
            return;
        }
        String email = event.email() == null ? null : event.email().value();
        admins.save(Admin.provision(event.userId(), email, displayName(event.firstName(), event.lastName()),
                AdminPermission.all(), null, clock.instant()));
    }

    @ApplicationModuleListener
    void on(IamEvent.UserRoleChanged event) {
        Optional<Admin> existing = admins.findById(event.userId());
        if (event.newRole() == Role.ADMIN) {
            if (existing.isPresent() && existing.get().isActive()) {
                return; // the use case already wrote it, curated permissions and all
            }
            UserDirectory.UserContact contact = users.findContact(event.userId()).orElse(null);
            String email = contact == null ? null : contact.email();
            String name = contact == null ? null : contact.displayName();
            if (existing.isPresent()) {
                Admin admin = existing.get();
                admin.recordAccountDetails(email, name);
                admin.reactivate(Set.of(), null, clock.instant());
                admins.save(admin);
            } else {
                admins.save(Admin.provision(event.userId(), email, name, Set.of(), null, clock.instant()));
            }
            return;
        }
        // Any other role means the account is no longer staff.
        existing.filter(Admin::isActive).ifPresent(admin -> {
            admin.revoke(null, clock.instant());
            admins.save(admin);
        });
    }

    @ApplicationModuleListener
    void on(IamEvent.UserDeleted event) {
        admins.findById(event.userId()).ifPresent(admin -> {
            admin.erase(clock.instant());
            admins.save(admin);
        });
    }

    /**
     * The account's sign-in address moved (the verified email-change flow) — this module's copy follows,
     * name untouched. Idempotent: a redelivery writes the same value again, harmlessly.
     */
    @ApplicationModuleListener
    void on(IamEvent.UserEmailChanged event) {
        admins.findById(event.userId()).ifPresent(admin -> {
            admin.recordAccountDetails(event.newEmail(), admin.displayName());
            admins.save(admin);
        });
    }

    private static String displayName(String firstName, String lastName) {
        String first = firstName == null ? "" : firstName.trim();
        String last = lastName == null ? "" : lastName.trim();
        String joined = (first + " " + last).trim();
        return joined.isEmpty() ? null : joined;
    }
}
