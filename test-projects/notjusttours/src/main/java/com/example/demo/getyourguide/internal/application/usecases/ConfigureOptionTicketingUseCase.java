package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
/** Configure only ticketing through the owning draft product, preserving sibling options and other sections.
 * Requires admin context, owner version and retry key. Repeated identical settings do not increment revision.
 * Validate the explicit policy before saving. This does not establish live sales readiness. */
public interface ConfigureOptionTicketingUseCase {
    Result<UseCaseContract.ProductView,UseCaseContract.Failure> execute(Command command);
    record Command(UseCaseContract.AdminContext context,UUID productId,UUID optionId,long expectedVersion,com.example.demo.getyourguide.internal.domain.product.ticketing.TicketingPolicy policy, String catalogFingerprint) {
        public Command(UseCaseContract.AdminContext context,UUID productId,UUID optionId,long expectedVersion,com.example.demo.getyourguide.internal.domain.product.ticketing.TicketingPolicy policy) {
            this(context,productId,optionId,expectedVersion,policy,null);
        }
    }
}
