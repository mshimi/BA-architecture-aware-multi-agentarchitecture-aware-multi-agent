package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
/** Legacy internal notes command retained for compatibility with saved drafts; not required by GYG.
 * Cancellation reference/text are optional and are not sent through the Supplier API.
 * Requires admin context, owner version and retry key. Repeated identical settings do not increment revision.
 * Validate optional note lengths before saving. This does not establish live sales readiness. */
public interface ConfigureOptionBookingTermsUseCase {
    Result<UseCaseContract.ProductView,UseCaseContract.Failure> execute(Command command);
    record Command(UseCaseContract.AdminContext context,UUID productId,UUID optionId,long expectedVersion,com.example.demo.getyourguide.internal.domain.shared.ChannelBookingTerms policy) {}
}
