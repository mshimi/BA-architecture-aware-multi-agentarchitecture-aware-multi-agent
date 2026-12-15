package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.AdminContext;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.ProductView;
import com.example.demo.getyourguide.internal.domain.product.ProductContent;
import com.example.demo.shared.domain.Result;
import java.util.Optional;

/**
 * UC-01 - Create a local draft product.
 *
 * <p>The environment is fixed at creation. Incomplete initial content is allowed. Persist
 * a product without options and record the authenticated administrator in its audit.
 * The command key protects duplicate creation: identical retries return the original
 * product; conflicting reuse fails. No remote listing or inventory is created.
 *
 * <p>Implemented by CreateProductHandler. Source-based creation has separate use-case interfaces.
 * See the module's doc/IMPLEMENTATION_STATUS.md for the delivered command contract.
 */
public interface CreateDraftProductUseCase {

    Result<ProductView, Failure> execute(Command command);

    /** Authenticated context and optional initial channel content. */
    record Command(AdminContext context, Optional<ProductContent> initialContent) {}
}
