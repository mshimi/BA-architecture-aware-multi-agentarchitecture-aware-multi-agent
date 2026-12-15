package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.*;
import java.util.*;

/** Admin organization and inspection of shared resource pools; all mutations are versioned and retry-safe. */
public interface InventoryAdminUseCase {
    /** Create/reuse the canonical pool and bind selected children atomically through their product owner. */
    PoolView prepare(Prepare command);
    /** Revise the default, after validating every stored bucket; no new source capacity is invented. */
    PoolView configure(Configure command);
    /** Set or remove one day's override. Null means inherit the pool default. */
    PoolView override(Override command);
    /** Fetch the explicit source fixture outside the write transaction, then apply it without resetting claims. */
    PoolView refresh(Refresh command);
    /** Reads never create a pool or allocate seats. */
    List<PoolView> inspect(ChannelEnvironment environment,UUID productId,LocalDate date);
    record Prepare(UseCaseContract.AdminContext context,UUID productId,long productVersion,UUID excursionId,List<UUID> optionIds,String label,LocalDate date) {}
    record Configure(UseCaseContract.AdminContext context,UUID poolId,long expectedVersion,String label,GygSeatLimit limit,boolean paused,LocalDate date) {}
    record Override(UseCaseContract.AdminContext context,UUID poolId,LocalDate date,long expectedVersion,GygSeatLimit limit) {}
    record Refresh(UseCaseContract.AdminContext context,UUID poolId,LocalDate date) {}
    record LinkedOption(UUID productId,UUID optionId,com.example.demo.shared.domain.i18n.Translated<String> title,String supplierProductId) {}
    record BucketView(String key,int sourceCapacity,int otherChannelCommitted,int held,int booked,int effectiveLimit,int available,int deficit) {}
    record PoolView(UUID id,long version,UUID excursionId,String label,GygSeatLimit limit,boolean paused,LocalDate date,
        Long dayVersion,GygSeatLimit overrideLimit,String scope,String unit,String origin,Instant observedAt,Instant validUntil,
        String blockedReason,List<BucketView> buckets,List<LinkedOption> options) {}
}
