package com.example.demo.shared.cron;

/**
 * A background job triggerable over HTTP — the contract between a module-internal job bean and the
 * {@code POST /internal/cron/{name}} dispatcher. Implementations register as ordinary beans (usually
 * package-private, inside their own module) and are collected by interface, the same cross-module wiring
 * the {@code SoldSeatsProvider} SPI uses — no module ever imports another's internals.
 *
 * <p>This replaced in-JVM {@code @Scheduled} annotations (2026-08): the schedules live in Cloud Scheduler
 * now (one HTTP job per {@link #name()}, documented in {@code docs/deployment/04-cloud-scheduler-crons.md}),
 * which is what lets Cloud Run bill CPU per request instead of around the clock. The two SSE heartbeats are
 * deliberately NOT this: they keep {@code @Scheduled}, because an open SSE stream is an in-flight request —
 * CPU is allocated exactly while there is someone to heartbeat.
 */
public interface CronJob {

    /**
     * The job's stable handle in the trigger URL — kebab-case, unique app-wide (the dispatcher refuses to
     * start on a duplicate). Renaming one is an API change for the Cloud Scheduler job that calls it.
     */
    String name();

    /**
     * One run, executed synchronously on the request thread — that is the point: the work happens while
     * CPU is allocated. Throw to fail the run (the dispatcher answers 500 and Cloud Scheduler records a
     * failed execution); jobs that tolerate partial failure catch per item and return normally.
     */
    void run();
}
