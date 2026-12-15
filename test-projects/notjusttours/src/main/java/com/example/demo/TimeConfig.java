package com.example.demo;

import com.example.demo.shared.domain.time.BusinessTime;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The application's ONE clock — everything that asks "what time is it?" injects this and nothing else.
 *
 * <p>It ticks in the business zone ({@link BusinessTime#ZONE}, Hurghada/Egypt): {@code clock.instant()}
 * is identical to a UTC clock's (instants are zone-free), but {@code LocalDate.now(clock)} and friends
 * read the business calendar — which is what every such call in this codebase means. It lived in the iam
 * module as {@code Clock.systemUTC()} before this class existed, which put the injectable clock and the
 * business zone in quiet disagreement; iam's own docs asked for the move.
 *
 * <p><strong>Why the root package.</strong> This bean is cross-cutting: components in nearly every module
 * inject it. A {@code @ApplicationModuleTest} slice bootstraps only its own module's beans and excludes
 * every other module's — including {@code shared}'s scanned configurations and even auto-configurations
 * living inside a module's package — so a clock owned by any module would be missing from every other
 * module's slice. The root package belongs to no module and is part of every bootstrap, exactly like
 * {@code DemoApplication} itself. Do not move this into a module.
 *
 * <p><strong>The house rule on time</strong> (decided 2026-08-10, with the app-wide sweep):
 * <ul>
 *   <li>Anything that DECIDES behaviour — an expiry, a booking window, a deadline, an eligibility
 *       check — takes this {@code Clock} (or a {@code now} threaded from one). Never a static
 *       {@code *.now()}: a decision no test can pin is a decision nobody can trust.</li>
 *   <li>Occurrence STAMPS — an event's {@code occurredAt}, an entity's {@code createdAt}/
 *       {@code updatedAt} — may self-stamp with {@code Instant.now()}. They record when something was
 *       written and gate nothing; sweeping them would touch every publisher for zero behaviour change.</li>
 *   <li>Wall-time and calendar reads go through {@link BusinessTime#now(Clock)} /
 *       {@link BusinessTime#today(Clock)}; scheduled jobs pin {@code zone = BusinessTime.ZONE_ID} so
 *       "03:15" means 03:15 where the boats leave.</li>
 * </ul>
 */
@Configuration
public class TimeConfig {

    @Bean
    Clock clock() {
        return Clock.system(BusinessTime.ZONE);
    }
}
