package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Page;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.PageRequest;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.SupplierOptionView;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.Result;

/**
 * UC-10 - Read option-level supplier products and configuration.
 *
 * <p>The API productId identifies an option, not its local parent activity. Return prepared,
 * eligible onboarding options without requiring every remote option ID to be known.
 * Do not expose incomplete drafts or another environment. Supplier API list/detail/category
 * serialization belongs to the adapter; this query returns local application views.
 * Pagination must be bounded and stable when implemented.
 *
 * <p>Implemented by DiscoverSavedSupplierProducts. Sandbox permits configured local drafts; other
 * environments require enabled products/options. Disabled, archived and incomplete options are
 * excluded. Remote IDs and remaining seats are not onboarding prerequisites. Pagination is
 * keyset-based on the saved supplier option ID, with environment-bound opaque cursors.
 * See the module's docs/use-cases.md, UC-10.
 */
public interface DiscoverSupplierProductsUseCase {

    /** Lists eligible supplier options using an opaque continuation cursor. */
    Result<Page<SupplierOptionView>, Failure> list(ListQuery query);

    /** Resolves one eligible supplier option including its category configuration. */
    Result<SupplierOptionView, Failure> get(GetQuery query);

    /** Trusted adapter environment and bounded page request. */
    record ListQuery(ChannelEnvironment environment, PageRequest page) {}

    /** Stable option-level supplier identity in the authenticated environment. */
    record GetQuery(ChannelEnvironment environment, SupplierProductId supplierProductId) {}
}

