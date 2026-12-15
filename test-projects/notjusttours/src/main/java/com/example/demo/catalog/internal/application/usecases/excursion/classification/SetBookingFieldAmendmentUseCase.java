package com.example.demo.catalog.internal.application.usecases.excursion.classification;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.classification.BookingFieldAmendment;
import com.example.demo.catalog.internal.domain.excursion.classification.ClassificationEdit;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sets the excursion's booking-field amendment rule — whether guests may still change the answers they gave at
 * checkout, and the cut-off in hours before the trip starts.
 *
 * <p>Only ever applies to bookings taken <strong>after</strong> the change: every booking freezes the rule it
 * was made under into its own snapshot, so tightening the policy cannot retroactively lock out a guest who
 * booked under the looser one.
 */
@UseCase
public class SetBookingFieldAmendmentUseCase
        extends ExcursionUseCase<SetBookingFieldAmendmentUseCase.Command, Void> {

    public SetBookingFieldAmendmentUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /**
     * @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check).
     * @param amendment           the new rule; never null — pass {@link BookingFieldAmendment#defaults()} to reset.
     */
    public record Command(UUID excursionId, UUID requesterSupplierId, BookingFieldAmendment amendment) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            excursion.updateClassification(ClassificationEdit.ofAmendment(command.amendment()));
            save(excursion);
            return Result.success(null);
        });
    }
}
