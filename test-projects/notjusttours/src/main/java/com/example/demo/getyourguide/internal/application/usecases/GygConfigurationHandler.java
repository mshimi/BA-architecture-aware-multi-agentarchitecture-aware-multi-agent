package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.domain.configuration.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
public class GygConfigurationHandler implements GygConfigurationUseCase {
    private final GygConfigurationRepository repository;
    private final Clock clock;
    public GygConfigurationHandler(GygConfigurationRepository repository,Clock clock) { this.repository=repository;this.clock=clock; }
    public Optional<GygConfiguration> inspect(ChannelEnvironment env) { return repository.find(env); }
    @Transactional
    public GygConfiguration configure(UseCaseContract.AdminContext context,long expected,BigDecimal commission,int leadHours) {
        if(context==null || context.actorId()==null || context.environment()==null) throw new IllegalArgumentException("Administrator context is required");
        if(expected < -1 || expected==Long.MAX_VALUE) throw new IllegalArgumentException("Invalid configuration version");
        return repository.save(new GygConfiguration(context.environment(),expected+1,commission,leadHours,context.actorId(),clock.instant()),expected);
    }
}
