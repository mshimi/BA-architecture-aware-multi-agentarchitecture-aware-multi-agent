package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.AdminContext;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.ProductView;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.SalesTarget;
import com.example.demo.shared.domain.Result;

/**
 * UC-09 - Disable or archive local product/option sales.
 *
 * <p>Disablement gates new reservations; product disablement leaves child intent intact.
 * Archival retains history and prevents ordinary edits. Neither action cancels bookings
 * nor releases existing holds; valid hold confirmation and cancellation stay addressable.
 * Save applicable availability-notification work with the local change. This operation
 * does not claim remote deactivation or delete referenced products.
 *
 * <p>Contract only. Implementations, validation and transaction handling are deferred.
 * See the module's docs/use-cases.md, UC-09.
 */
public interface DisableOrArchiveSalesUseCase {

    Result<ProductView, Failure> execute(Command command);

    /** Lifecycle change with an auditable reason. */
    record Command(AdminContext context, SalesTarget target, long expectedVersion,
                   Operation operation, String reason) {}

    /** Local lifecycle operations; neither is remote cancellation. */
    enum Operation { DISABLE, ARCHIVE }
}

