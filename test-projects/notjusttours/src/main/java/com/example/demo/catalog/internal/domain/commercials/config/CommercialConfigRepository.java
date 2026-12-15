package com.example.demo.catalog.internal.domain.commercials.config;

import java.util.Optional;
import java.util.UUID;

/** Repository port for the per-excursion {@link CommercialConfig}. Implemented by an infrastructure adapter. */
public interface CommercialConfigRepository {

    CommercialConfig save(CommercialConfig config);

    Optional<CommercialConfig> findByExcursionId(UUID excursionId);
}
