package com.example.demo.admin.internal.application;

import com.example.demo.admin.AdminPermission;
import com.example.demo.admin.internal.domain.admin.Admin;
import com.example.demo.admin.internal.domain.admin.AdminRepository;
import com.example.demo.iam.Role;
import com.example.demo.iam.UserDirectory;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gives every ADMIN account that predates this module its record — with every permission. Those admins had full
 * power under role-only authorization; taking any of it away on the day permissions arrive would be a surprise, and
 * taking {@code MANAGE_ADMINS} away from all of them would lock the console's admin management for good. Runs on
 * every boot and is idempotent: an account with a record is left exactly as it is, so a later revocation or a
 * curated permission set is never undone by a restart.
 *
 * <p>Ordered after {@code iam}'s seeder (default order), so on a fresh environment the seeded bootstrap admin is
 * either provisioned here or, if its registration event has already been consumed, found and left alone — either
 * way it ends up with everything.
 */
@Component
@Order(100)
class AdminBackfillRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBackfillRunner.class);

    private final UserDirectory users;
    private final AdminRepository admins;
    private final Clock clock;

    AdminBackfillRunner(UserDirectory users, AdminRepository admins, Clock clock) {
        this.users = users;
        this.admins = admins;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        int backfilled = 0;
        for (UserDirectory.UserContact contact : users.findContactsByRole(Role.ADMIN)) {
            if (admins.findById(contact.userId()).isPresent()) {
                continue;
            }
            admins.save(Admin.provision(contact.userId(), contact.email(), contact.displayName(),
                    AdminPermission.all(), null, clock.instant()));
            backfilled++;
        }
        if (backfilled > 0) {
            log.info("admin backfill: provisioned {} administrator record(s) with every permission", backfilled);
        }
    }
}
