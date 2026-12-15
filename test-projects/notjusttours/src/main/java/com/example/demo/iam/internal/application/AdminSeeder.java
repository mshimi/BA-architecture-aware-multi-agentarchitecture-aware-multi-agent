package com.example.demo.iam.internal.application;

import com.example.demo.iam.Role;
import com.example.demo.iam.internal.domain.user.Email;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserName;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.shared.inputs.UserPassword;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds the bootstrap administrator at startup, so a fresh environment (or a reset dev database) has a
 * working admin sign-in without a manual promote flow. Runs on every boot and is idempotent: with no
 * {@code app.seed.admin.*} credentials configured it does nothing, and an already-existing account with
 * the configured email is never touched — not even its password, so rotating the env var does not
 * overwrite a changed one.
 *
 * <p>The configured password must satisfy {@link UserPassword}'s rules; a weak value refuses the boot
 * (misconfiguration should fail here, not at the first sign-in). The plaintext is bcrypt-hashed and never
 * logged.
 */
@Component
@EnableConfigurationProperties(AdminSeedProperties.class)
class AdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AdminSeedProperties properties;

    AdminSeeder(UserRepository users, PasswordEncoder passwordEncoder, AdminSeedProperties properties) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.configured()) {
            log.debug("admin seed: no app.seed.admin credentials configured - skipping");
            return;
        }
        Email email = new Email(properties.email());
        Optional<User> existing = users.findByEmail(email.value());
        if (existing.isPresent()) {
            if (existing.get().role() != Role.ADMIN) {
                log.warn("admin seed: {} already exists with role {} - leaving it untouched",
                        email.value(), existing.get().role());
            }
            return;
        }
        UserPassword password = new UserPassword(properties.password()); // weak value -> boot fails here
        User admin = User.provisionAdmin(email,
                new UserName(properties.firstName(), properties.lastName()),
                passwordEncoder.encode(password.value()));
        users.save(admin);
        log.info("admin seed: provisioned administrator {}", email.value());
    }
}
