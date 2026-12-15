package com.example.demo.catalog.internal.web.views;

import com.example.demo.catalog.internal.queries.views.ConfigRow;
import org.springframework.stereotype.Component;

/**
 * Assembles an {@link ExcursionConfigView} from a catalog {@link ConfigRow}. Like the other commercials mappers
 * there is no cross-module enrichment — a straight copy plus the derived {@code active} flag. The never-null
 * default (for an excursion with no persisted config) is handled upstream in {@code CommercialsQueries.config}; a
 * default row simply carries a null {@code updatedAt}, which {@code @JsonInclude(NON_NULL)} then omits.
 */
@Component
public class ConfigViewMapper {

    /** The config view from its row ({@code active} = the config's status is ACTIVE). */
    public ExcursionConfigView toView(ConfigRow row) {
        return ExcursionConfigView.builder()
                .excursionId(row.excursionId())
                .conflict(row.conflict())
                .offer(row.offer())
                .referencePax(row.referencePax())
                .rateWindowDays(row.rateWindowDays())
                .status(row.status())
                .active(row.status() == null ? null : row.status().isActive())
                .updatedAt(row.updatedAt())
                .build();
    }
}
