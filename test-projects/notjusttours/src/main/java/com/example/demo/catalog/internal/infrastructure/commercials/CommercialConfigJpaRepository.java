package com.example.demo.catalog.internal.infrastructure.commercials;

import com.example.demo.catalog.internal.domain.commercials.config.CommercialConfig;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link CommercialConfig} (keyed by excursion id). Package-private. */
interface CommercialConfigJpaRepository extends JpaRepository<CommercialConfig, UUID> {}
