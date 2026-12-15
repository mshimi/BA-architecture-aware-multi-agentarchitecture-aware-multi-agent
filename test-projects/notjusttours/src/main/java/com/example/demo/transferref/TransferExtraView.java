package com.example.demo.transferref;

import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;

/**
 * Read model for the {@code TransferExtra} aggregate (admin only — extras are not exposed to suppliers). Carries
 * the translated {@code title} / {@code description}, the physical size ({@code length}/{@code width}/{@code
 * height}), the {@code paxValue} and the {@code active} state.
 */
public record TransferExtraView(UUID id, Translated<String> title, Translated<String> description,
        double length, double width, double height, double paxValue, boolean active) {
}
