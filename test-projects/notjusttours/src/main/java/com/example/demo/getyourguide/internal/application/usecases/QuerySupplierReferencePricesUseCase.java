package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.product.pricing.CategoryRetailPrice;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.Result;
import java.util.List;
/** Read the earliest upcoming, fresh, revision-matched prepared departure's category prices.
 * This undated onboarding reference is not a replacement for dated availability prices.
 * No source gateway calls, quote preparation or writes occur here. */
public interface QuerySupplierReferencePricesUseCase {
    Result<List<CategoryRetailPrice>,Failure> execute(Query query);
    record Query(ChannelEnvironment environment,SupplierProductId supplierProductId) {}
}
