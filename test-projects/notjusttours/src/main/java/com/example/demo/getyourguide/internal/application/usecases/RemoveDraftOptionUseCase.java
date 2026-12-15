package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.shared.domain.Result;
import java.util.UUID;

/** Removes an unlinked, never-configured draft child through its draft owner. This is not sales archival.
 * Rejects a stale owner version, non-draft parent/child or a linked/configured option. Releases its area membership.
 * Repeated identical commands replay the original result, even though the option has been removed. */
public interface RemoveDraftOptionUseCase {
    Result<ProductView, Failure> execute(Command command);
    record Command(AdminContext context, UUID productId, UUID optionId, long expectedVersion) {}
}
