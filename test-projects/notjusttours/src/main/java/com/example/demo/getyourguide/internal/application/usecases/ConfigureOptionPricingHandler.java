package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.ports.OptionPricingSourceGateway;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.domain.Result;
import java.time.Clock;
import java.util.*;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

@Service
public class ConfigureOptionPricingHandler implements ConfigureOptionPricingUseCase {
    private final EditDraftProductHandler edits;
    private final OptionPricingSourceGateway sources;
    private final Clock clock;
    private final com.example.demo.getyourguide.internal.domain.configuration.GygConfigurationRepository configuration;
    public ConfigureOptionPricingHandler(EditDraftProductHandler edits, OptionPricingSourceGateway sources, Clock clock, com.example.demo.getyourguide.internal.domain.configuration.GygConfigurationRepository configuration) {
        this.configuration=configuration; this.edits = edits; this.sources = sources; this.clock = clock;
    }
    public Result<ProductView, Failure> execute(Command command) {
        return edits.edit(command.context(), command.productId(), command.expectedVersion(), "CONFIGURE_OPTION_PRICING",
                new Payload(command.optionId(), command.pricing()), product -> {
                    var option = product.snapshot().options().stream().filter(child -> child.id().equals(command.optionId())).findFirst()
                            .orElseThrow(() -> new NoSuchElementException("Option not found in this product"));
                    var input = command.pricing();
                    if (input == null || input.mode() == null || input.currency() == null) throw new IllegalArgumentException("Choose a pricing mode and currency");
                    RetailPricingPolicy pricing;
                    if (input.mode() == Mode.MANAGED) {
                        if (input.percentage() != null || input.adjustmentMethod() != null || input.roundingMode() != null)
                            throw new IllegalArgumentException("Managed prices cannot include source percentage settings");
                        if (input.prices() == null || input.prices().isEmpty() || input.prices().size() > 10)
                            throw new IllegalArgumentException("Provide between one and ten managed category prices");
                        var prices = input.prices().stream().map(price -> {
                            if (price == null || price.category() == null || price.amount() == null || price.amount().signum() < 0)
                                throw new IllegalArgumentException("Each category needs a nonnegative price");
                            try { price.amount().setScale(input.currency().fractionDigits(), RoundingMode.UNNECESSARY); }
                            catch (ArithmeticException excess) { throw new IllegalArgumentException("Prices must use the currency's decimal precision"); }
                            return new CategoryRetailPrice(price.category(), new Money(price.amount(),input.currency()),null);
                        }).sorted(Comparator.comparing(price -> price.category().name())).toList();
                        pricing = new RetailPricingPolicy.Managed(input.currency(),prices);
                    } else {
                        if (input.prices() != null && !input.prices().isEmpty()) throw new IllegalArgumentException("Source-derived pricing cannot include managed prices");
                        if(configuration.find(command.context().environment()).isEmpty()) throw new IllegalArgumentException("Save the GYG commission in GYG settings before configuring source prices");
                        if (input.adjustmentMethod() == null) throw new IllegalArgumentException("Choose how the source percentage is applied");
                        if (option.mapping() == null) throw new IllegalArgumentException("Option source mapping is required");
                        var source = sources.find(option.mapping().excursionId()).orElseThrow(() -> new IllegalArgumentException("The source excursion is unavailable"));
                        if(source.groupCosting() && option.mapping().privatePackage()==null)
                            throw new IllegalArgumentException("Configure a private package before deriving a fixed group selling price");
                        if(option.configuration()!=null && option.configuration().ticketing()!=null && source.groupCosting()!=(option.configuration().ticketing() instanceof com.example.demo.getyourguide.internal.domain.product.ticketing.TicketingPolicy.Group))
                            throw new IllegalArgumentException("Source pricing must use the same individual/group unit as the saved tickets");
                        if (source.costCurrency() == null || input.currency() != source.costCurrency())
                            throw new IllegalArgumentException("Source-derived pricing must currently use the source cost currency; automatic conversion is not configured");
                        var group = option.mapping().attendance() == null ? null : option.mapping().attendance().pickupGroup();
                        if (group != null && group.currency() != input.currency()) throw new IllegalArgumentException("Saved pickup-group currency differs from the source cost currency");
                        pricing = new RetailPricingPolicy.FromSource(input.currency(),input.percentage(),input.roundingMode(),input.adjustmentMethod());
                    }
                    return product.configureOptionPricing(command.optionId(),pricing,command.context().actorId(),clock.instant());
                });
    }
    private record Payload(UUID optionId, Input pricing) {}
}
