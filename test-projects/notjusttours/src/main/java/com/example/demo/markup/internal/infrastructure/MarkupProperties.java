package com.example.demo.markup.internal.infrastructure;

import com.example.demo.markup.MarkupProvider;
import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Markup configuration ({@code app.markup.*}). The synthetic fallback percentage used to be the hard-coded
 * {@link MarkupProvider#DEFAULT_PERCENTAGE} — a business-critical margin ops could only change with a
 * deploy; it is now an environment property (the constant remains as the default and for consumers'
 * documentation). Surfaced to the admin UI via {@code GET /api/admin/markups/config}.
 *
 * @param defaultPercentage the fallback margin applied when no active rule covers a request (default 50)
 */
@ConfigurationProperties("app.markup")
public record MarkupProperties(BigDecimal defaultPercentage) {

    public MarkupProperties {
        if (defaultPercentage == null) {
            defaultPercentage = MarkupProvider.DEFAULT_PERCENTAGE;
        }
    }
}
