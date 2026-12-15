package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.domain.configuration.GygConfiguration;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.math.BigDecimal;
import java.util.Optional;
/** Read and replace audited module defaults. A change affects future calculations, never stored booking prices.
 * No implicit option overrides or remote portal updates are performed. */
public interface GygConfigurationUseCase {
    Optional<GygConfiguration> inspect(ChannelEnvironment environment);
    /** Save with optimistic concurrency. -1 means this environment has not yet been configured. */
    GygConfiguration configure(UseCaseContract.AdminContext context,long expectedVersion,BigDecimal commissionPercentage,int minimumLeadHours);
}
