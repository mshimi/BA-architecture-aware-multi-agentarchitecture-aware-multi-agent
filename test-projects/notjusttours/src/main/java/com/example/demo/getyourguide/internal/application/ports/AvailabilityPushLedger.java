package com.example.demo.getyourguide.internal.application.ports;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.getyourguide.internal.external.GygSupplierApiClient.SlotVacancies;
import java.time.*;
import java.util.*;

/** Durable delivery state. Call all operations inside the caller's transaction.
 * Planner and sender use separate transaction locks so replicas never duplicate a batch. */
public interface AvailabilityPushLedger {
    record Change(long id, ChannelEnvironment environment, UUID poolId, LocalDate date) {}
    record Pending(ChannelEnvironment environment, String option, Instant start, SlotVacancies desired, int attempts) {}
    boolean lockPlanner();
    boolean lockSender();
    List<Change> claimChanges(int limit);
    void acknowledgeChanges(List<Change> changes, Instant now);
    void retainChangesSince(Instant before);
    List<SlotVacancies> plannedSlots(ChannelEnvironment env, String option, Instant from, Instant until);
    void plan(ChannelEnvironment env, String option, SlotVacancies desired, Instant now);
    int requestsSince(Instant before);
    List<Pending> due(Instant now, int limit);
    void attempted(Instant now);
    void accepted(Pending item, Instant now);
    void failed(Pending item, String error, boolean pending, Instant retry, Instant now);
    void abandonOption(ChannelEnvironment env, String option);
}
