package com.example.demo.shared.cron;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The single trigger surface for every {@link CronJob}: {@code POST /internal/cron/{name}}, called by the
 * Cloud Scheduler jobs (secured by {@code CronSecurityConfig} — the {@code X-Cron-Key} chain; nothing here
 * runs unauthenticated). The job executes <em>synchronously on the request thread</em>, which is the whole
 * design: under CPU throttling the instance has full CPU exactly while a request is in flight.
 *
 * <p>Answers: 404 for a name no bean carries (including the conditionally-disabled media sweepers — their
 * beans simply don't exist when the gate is off), 409 while the same job is already running, 200 with the
 * measured duration, 500 with the error name when the job throws (an explicit response, so Cloud Scheduler
 * marks the run failed; the shared error advice never sees this controller).
 *
 * <p>The overlap guard is a per-name {@link AtomicBoolean} — <strong>valid only while the service runs a
 * single instance</strong> ({@code --max-instances=1}, which the SSE registries require anyway). Scaling out
 * needs a database-level lock here first.
 */
@RestController
class CronDispatchController {

    private static final Logger log = LoggerFactory.getLogger(CronDispatchController.class);

    private final Map<String, CronJob> jobs;
    private final ConcurrentHashMap<String, AtomicBoolean> running = new ConcurrentHashMap<>();

    CronDispatchController(List<CronJob> jobs) {
        // Duplicate names would make a trigger ambiguous — refuse to start, not to dispatch.
        this.jobs = jobs.stream().collect(Collectors.toUnmodifiableMap(CronJob::name, job -> job));
    }

    @PostMapping("/internal/cron/{name:[a-z0-9-]+}")
    ResponseEntity<Map<String, Object>> trigger(@PathVariable String name) {
        CronJob job = jobs.get(name);
        if (job == null) {
            return ResponseEntity.notFound().build();
        }
        AtomicBoolean flag = running.computeIfAbsent(name, key -> new AtomicBoolean());
        if (!flag.compareAndSet(false, true)) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("job", name, "error", "already running"));
        }
        long started = System.nanoTime();
        try {
            log.info("cron [{}] starting", name);
            job.run();
            long durationMs = (System.nanoTime() - started) / 1_000_000;
            log.info("cron [{}] finished in {} ms", name, durationMs);
            return ResponseEntity.ok(Map.of("job", name, "durationMs", durationMs));
        } catch (RuntimeException e) {
            long durationMs = (System.nanoTime() - started) / 1_000_000;
            log.error("cron [{}] failed after {} ms", name, durationMs, e);
            return ResponseEntity.internalServerError().body(Map.of("job", name, "error", e.toString()));
        } finally {
            flag.set(false);
        }
    }
}
