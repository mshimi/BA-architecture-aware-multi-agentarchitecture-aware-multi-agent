package com.example.demo.catalog.internal.application.usecases.excursion.classification;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.classification.CustomInfoItem;
import com.example.demo.catalog.internal.domain.excursion.classification.InfoKind;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Authors a custom info line (an inclusion / exclusion / what-to-bring written for this excursion alone) and
 * returns its minted id. Refused by the domain when the kind is a notice, the text has no English or a blank /
 * over-long translation, or the excursion already carries its maximum. Nothing to validate against
 * {@code excursionref}: the line is the excursion's own, not a reference.
 *
 * <p>Admin-only today; the command still carries {@code requesterSupplierId} and loads through
 * {@code getForRequester} like every sibling, so a supplier route added later inherits the ownership guard.
 */
@UseCase
public class AddCustomInfoItemUseCase extends ExcursionUseCase<AddCustomInfoItemUseCase.Command, UUID> {

    public AddCustomInfoItemUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, InfoKind kind, Translated<String> text) {
    }

    @Override
    @Transactional
    public Result<UUID, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            CustomInfoItem item = excursion.addCustomInfoItem(command.kind(), command.text());
            save(excursion);
            return Result.success(item.id());
        });
    }
}
