package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.AdminContext;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.ProductView;
import com.example.demo.getyourguide.internal.domain.product.ProductContent;
import com.example.demo.shared.domain.Result;
import java.util.UUID;

/**
 * UC-02 - Replace channel-authored product content.
 *
 * <p>Only draft products can be edited in this release. Check the owning product version,
 * preserve creation audit, and update edit audit only for a real change. Source excursion
 * content is never overwritten. Existing media may be retained; added references must belong
 * to an excursion currently mapped to this product. Empty translations explicitly clear text.
 *
 * <p>The transaction and retry journal return the original product result for identical retries.
 * Readiness is a separate preview and is not evaluated by this edit.
 */
public interface EditProductContentUseCase {

    Result<ProductView, Failure> execute(Command command);

    /** Complete replacement content and the version the administrator edited. */
    record Command(AdminContext context, UUID productId, long expectedVersion, ProductContent content) {}

}
