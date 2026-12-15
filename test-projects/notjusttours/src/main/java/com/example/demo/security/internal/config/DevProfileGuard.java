package com.example.demo.security.internal.config;

import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Refuses to start the {@code dev} profile in a managed runtime.
 *
 * <p><strong>Why this exists.</strong> {@code application.properties} commits {@code spring.profiles.active=dev},
 * so {@code dev} is what the application falls back to when nothing says otherwise — and the dev profile drops the
 * {@code Secure} flag from the auth cookie, points the frontend at {@code localhost}, and (when
 * {@code app.dev.inject-auth} is set) authenticates every {@code /api/**} request as a full-power admin. The only
 * thing keeping that off a {@code --allow-unauthenticated} Cloud Run service was one {@code SPRING_PROFILES_ACTIVE}
 * line in {@code docs/deployment/backend-env.yaml}, whose own comment warns that "forgetting this line ships an
 * admin backdoor". A manual {@code gcloud run deploy}, a console redeploy, or an edit to that file all bypass it.
 *
 * <p>That is a fail-<em>open</em> arrangement: the safe outcome depended on someone remembering. This inverts it.
 * Cloud Run always injects {@code K_SERVICE} into the container, so its presence is a reliable statement that this
 * is a deployed service rather than a developer's machine. Booting {@code dev} there is never legitimate — every
 * value the profile sets is wrong for a real deployment — so the context fails to refresh, the startup probe never
 * passes, and the revision never receives traffic.
 *
 * <p>There is deliberately <strong>no override property</strong>. An escape hatch is the thing that eventually gets
 * set. A deployed environment that needs its own settings should get its own profile, next to {@code prod}.
 */
@Component
@Profile("dev")
class DevProfileGuard {

    /** Set by Cloud Run in every container it runs; absent on a developer machine. */
    private static final String MANAGED_RUNTIME_MARKER = "K_SERVICE";

    DevProfileGuard(Environment environment) {
        String service = environment.getProperty(MANAGED_RUNTIME_MARKER);
        if (StringUtils.hasText(service)) {
            throw new IllegalStateException(("The 'dev' profile is active on the deployed service '%s'. The dev "
                    + "profile disables cookie security and can auto-authenticate every request as an admin, so it "
                    + "must never run outside a developer machine. Set SPRING_PROFILES_ACTIVE=prod (see "
                    + "docs/deployment/backend-env.yaml).").formatted(service));
        }
    }
}
