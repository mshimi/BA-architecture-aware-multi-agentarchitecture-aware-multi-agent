package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
/** Configure only attendance through the owning draft product, preserving sibling options and other sections.
 * Requires admin context, owner version and retry key. Repeated identical settings do not increment revision.
 * Attendance is resolved from existing source mappings; clients cannot supply replacement areas. */
public interface ConfigureOptionAttendanceUseCase {
    Result<UseCaseContract.ProductView,UseCaseContract.Failure> execute(Command command);
    record Command(UseCaseContract.AdminContext context,UUID productId,UUID optionId,long expectedVersion) {}
}
