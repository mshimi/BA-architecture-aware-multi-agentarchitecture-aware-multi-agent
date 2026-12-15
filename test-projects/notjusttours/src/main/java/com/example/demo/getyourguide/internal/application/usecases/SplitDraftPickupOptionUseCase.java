package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;
import java.util.List;

/** Replaces an unlinked, never-configured draft pickup group with one fresh option per member area.
 * The admin reviews area-specific titles; descriptions come from the original option. Backend resolves current
 * source attendance rules and requires exactly the saved member areas. The entire split is atomic, versioned and
 * retry-safe. Source title labels are suggestions supplied by the UI, just like other channel-authored wording. */
public interface SplitDraftPickupOptionUseCase {
    Result<ProductView, Failure> execute(Command command);
    record Command(AdminContext context, UUID productId, UUID optionId, long expectedVersion, List<AreaTitle> titles) {
        public Command { titles = titles == null ? List.of() : List.copyOf(titles); }
    }
    record AreaTitle(UUID areaId, Translated<String> title) {}
}
