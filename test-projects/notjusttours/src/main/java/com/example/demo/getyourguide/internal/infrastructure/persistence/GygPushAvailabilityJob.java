package com.example.demo.getyourguide.internal.infrastructure.persistence;

import com.example.demo.getyourguide.internal.application.usecases.AvailabilityPushPlanner;
import com.example.demo.getyourguide.internal.application.usecases.AvailabilityPushSender;
import com.example.demo.shared.cron.CronJob;
import org.springframework.stereotype.Component;

/** Shared cron dispatcher entry point; delivery remains in the application use cases. */
@Component
public class GygPushAvailabilityJob implements CronJob {
    private final AvailabilityPushPlanner planner;
    private final AvailabilityPushSender sender;
    public GygPushAvailabilityJob(AvailabilityPushPlanner planner,AvailabilityPushSender sender) {
        this.planner=planner;this.sender=sender;
    }
    public String name() { return "gyg-push-availability"; }
    public void run() { plan();send(); }
    public void plan() { planner.plan(); }
    public void send() { sender.send(); }
}
