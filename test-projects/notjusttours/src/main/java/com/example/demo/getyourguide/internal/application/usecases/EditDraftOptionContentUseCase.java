package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;

/** Replaces draft option wording through its owning draft product. Keeps identities, mapping and siblings intact.
 * An empty translation map clears text. The administrator must submit the product version they edited.
 * The result is the saved product; readiness is a separate future preview. */
public interface EditDraftOptionContentUseCase {
    Result<ProductView, Failure> execute(Command command);
    record Command(AdminContext context, UUID productId, UUID optionId, long expectedVersion,
                   Translated<String> title, Translated<String> description) {}
}
