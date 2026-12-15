package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.AdminContext;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.EligibilityReport;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.ProductView;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.SalesTarget;
import com.example.demo.shared.domain.Result;

/**
 * UC-08 - Enable the local sales intent of a product or option.
 *
 * <p>Check configuration readiness and source/channel policy. A product requires at least
 * one ready enabled option. Effective new sales require both parent and child enabled;
 * sold-out dates do not themselves invalidate configuration. Archived targets cannot be
 * enabled. This operation does not publish or reactivate a remote listing.
 *
 * <p>Contract only. Implementations, validation and transaction handling are deferred.
 * See the module's docs/use-cases.md, UC-08.
 */
public interface EnableLocalSalesUseCase {

    Result<Response, Failure> execute(Command command);

    /** Explicit product or option target and optimistic parent version. */
    record Command(AdminContext context, SalesTarget target, long expectedVersion) {}

    /** Updated local intent and effective eligibility, separate from remote state. */
    record Response(ProductView product, EligibilityReport eligibility) {}
}

