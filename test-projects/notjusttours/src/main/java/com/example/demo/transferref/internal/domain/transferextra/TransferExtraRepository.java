package com.example.demo.transferref.internal.domain.transferextra;

import java.util.Optional;
import java.util.UUID;

/** Domain repository (port) for the {@link TransferExtra} aggregate. Implemented by an infrastructure adapter. */
public interface TransferExtraRepository {

    TransferExtra save(TransferExtra transferExtra);

    Optional<TransferExtra> findById(UUID id);

    /** Whether an extra with this English title exists, case-insensitively — the uniqueness proxy (F2). */
    boolean existsByEnglishTitle(String englishTitle);

    /** {@link #existsByEnglishTitle}, ignoring the row being edited. */
    boolean existsByEnglishTitleExcluding(String englishTitle, UUID excludeId);
}
