package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.PreparedPrivateDeparture;
import com.example.demo.getyourguide.internal.domain.inventory.PrivateResourceCapacity;
import com.example.demo.shared.domain.i18n.Translated;
import java.time.*;
import java.util.*;
/** Configure an explicit private package, then prepare dated offers for its shared resource pool.
 * Configuring never publishes or enables sales. Preparation uses authenticated catalog costs, copies prices
 * into GYG. Managed capacity is owned by GYG; simulation is Sandbox-only. Cross-channel events remain separate. */
public interface PrivatePackageAdminUseCase {
    UseCaseContract.ProductView configure(Configure command);
    List<PreparedPrivateDeparture> prepare(Prepare command);
    List<PreparedPrivateDeparture> prepareManaged(PrepareManaged command);
    record Configure(UseCaseContract.AdminContext context,UUID productId,UUID optionId,long expectedVersion,
        int maximumParticipants,boolean copy,Translated<String> title) {}
    record Prepare(UseCaseContract.AdminContext context,UUID productId,UUID optionId,long expectedVersion,
        LocalDate date,List<LocalTime> startTimes,int simulatedResources) {}
    record PrepareManaged(UseCaseContract.AdminContext context,UUID productId,UUID optionId,long expectedVersion,
        long expectedInventoryVersion,LocalDate date,List<LocalTime> startTimes,PrivateResourceCapacity capacity) {}
}
