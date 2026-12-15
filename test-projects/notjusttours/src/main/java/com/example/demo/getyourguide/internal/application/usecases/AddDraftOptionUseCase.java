package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.AdminContext;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.ProductView;
import com.example.demo.getyourguide.internal.application.usecases.ProductCreation.OptionInput;

/**
 * UC-03 - Add an excursion-backed draft option to its owning product.
 *
 * <p>Resolve the stable source excursion UUID through a gateway, never a LiveExcursion
 * projection ID. Allocate a local option ID and a stable option-level supplier product
 * ID. Multiple options may reference the same excursion. Additional starting times
 * belong to the same option, without allocating another identity. Reject archived
 * parents and stale versions; drafts may have no complete configuration yet.
 *
 * <p>This release requires a draft parent and supports meeting point, single-area pickup and
 * matching/highest-price pickup groups. The backend resolves the same source rules as creation,
 * rejects overlapping areas and caps the owner at 100 options. An identical retry returns the original product.
 */
public interface AddDraftOptionUseCase {

    Result<ProductView, Failure> execute(Command command);

    /** Source mapping and initial title; the product owns the new option. */
    record Command(AdminContext context, UUID productId, long expectedVersion, OptionInput option) {}
}
