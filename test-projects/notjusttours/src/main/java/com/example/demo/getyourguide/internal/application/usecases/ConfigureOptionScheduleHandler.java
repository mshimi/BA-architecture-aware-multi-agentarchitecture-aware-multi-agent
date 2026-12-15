package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.ports.OptionScheduleSourceGateway;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy;
import com.example.demo.shared.domain.Result;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ConfigureOptionScheduleHandler implements ConfigureOptionScheduleUseCase {
    private final EditDraftProductHandler edits;
    private final OptionScheduleSourceGateway sources;
    private final Clock clock;
    public ConfigureOptionScheduleHandler(EditDraftProductHandler edits, OptionScheduleSourceGateway sources, Clock clock) {
        this.edits = edits; this.sources = sources; this.clock = clock;
    }
    public Result<ProductView, Failure> execute(Command command) {
        return edits.edit(command.context(), command.productId(), command.expectedVersion(), "CONFIGURE_OPTION_SCHEDULE",
                new Payload(command.optionId(), command.schedule()), product -> {
                    var option = product.snapshot().options().stream().filter(child -> child.id().equals(command.optionId())).findFirst()
                            .orElseThrow(() -> new NoSuchElementException("Option not found in this product"));
                    if (option.mapping() == null) throw new IllegalArgumentException("Option source mapping is required");
                    var source = sources.find(option.mapping().excursionId())
                            .orElseThrow(() -> new IllegalArgumentException("The source excursion is unavailable"));
                    var input = command.schedule();
                    if (input == null || input.mode() == null) throw new IllegalArgumentException("Choose a schedule mode");
                    var times = input.startTimes() == null ? List.<java.time.LocalTime>of() : input.startTimes();
                    var ranges = input.dateRanges() == null ? List.<com.example.demo.getyourguide.internal.domain.shared.DateRange>of() : input.dateRanges();
                    OptionSchedulePolicy policy;
                    if (input.mode() == Mode.INHERIT_SOURCE) {
                        if (!times.isEmpty() || !ranges.isEmpty()) throw new IllegalArgumentException("Inherited schedules cannot include time or date filters");
                        policy = new OptionSchedulePolicy.InheritSourceDepartures();
                    } else {
                        if (times.stream().anyMatch(java.util.Objects::isNull) || !source.startTimes().containsAll(times)) throw new IllegalArgumentException("Selected starting times are no longer in the source schedules. Reload source times.");
                        policy = new OptionSchedulePolicy.RestrictSourceDepartures(new HashSet<>(times), ranges);
                    }
                    return product.configureOptionSchedule(command.optionId(), policy, command.context().actorId(), clock.instant());
                });
    }
    private record Payload(UUID optionId, Input schedule) {}
}
