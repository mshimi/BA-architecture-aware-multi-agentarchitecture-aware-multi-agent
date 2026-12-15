package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketingPolicy;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The one readiness rule shared by discovery, availability, the private sandbox and the enable transition.
 * Configuration completeness is separate from lifecycle intent, and both are separate from live capacity.
 */
public final class SalesReadiness {
    private SalesReadiness() {}

    /** Effective new sales: both product and option enabled, or a sandbox draft. */
    public static boolean lifecycle(ChannelEnvironment environment, ProductState product, OptionState option) {
        boolean sandbox = environment == ChannelEnvironment.SANDBOX;
        return (product == ProductState.ENABLED || sandbox && product == ProductState.DRAFT)
                && (option == OptionState.ENABLED || sandbox && option == OptionState.DRAFT);
    }

    /** Saved sections only, no title: availability fixtures without wording still answer vacancies. */
    public static ReadinessReport configured(ExcursionMapping mapping, OptionConfiguration c) {
        var issues = new ArrayList<Issue>();
        if (c == null || c.attendance() == null) issues.add(issue("ATTENDANCE_MISSING", "attendance", "Configure attendance"));
        if (c == null || c.schedule() == null) issues.add(issue("SCHEDULE_MISSING", "schedule", "Configure the schedule"));
        if (c == null || c.pricing() == null) issues.add(issue("PRICING_MISSING", "pricing", "Configure the selling price"));
        if (c == null || c.inventory() == null) issues.add(issue("INVENTORY_MISSING", "inventory", "Bind the option to a seat pool or private package"));
        boolean privatePackage = mapping != null && mapping.privatePackage() != null;
        if (c == null || c.ticketing() == null) issues.add(issue("TICKETING_MISSING", "ticketing", "Configure ticket categories"));
        else if (privatePackage ? !(c.ticketing() instanceof TicketingPolicy.Group)
                : !(c.ticketing() instanceof TicketingPolicy.Individual individual && !individual.categories().isEmpty()))
            issues.add(issue("TICKETING_SHAPE", "ticketing", privatePackage
                    ? "A private package sells one group ticket" : "Individual options need at least one ticket category"));
        return new ReadinessReport(issues.isEmpty(), List.copyOf(issues));
    }

    /** Discovery-grade readiness: configured, with wording and within the channel's policy for this environment. */
    public static ReadinessReport option(ChannelEnvironment environment, ProductContent content, Translated<String> title,
                                         ExcursionMapping mapping, OptionConfiguration c) {
        var issues = new ArrayList<>(configured(mapping, c).issues());
        if (DiscoverSavedSupplierProducts.title(content == null ? ProductContent.empty() : content, title).isBlank())
            issues.add(issue("TITLE_MISSING", "title", "Give the option or its product a title"));
        return new ReadinessReport(issues.isEmpty(), List.copyOf(issues));
    }

    public static ReadinessReport option(ChannelEnvironment environment, GygProduct.State product, GygOption.State option) {
        return option(environment, product.content(), option.title(), option.mapping(), option.configuration());
    }

    public static ReadinessReport option(ChannelEnvironment environment, ProductView product, OptionView option) {
        return option(environment, product.content(), option.title(), option.mapping(), option.configuration().orElse(null));
    }

    /** A product is ready to enable when at least one option is enabled and ready. */
    public static ReadinessReport product(ChannelEnvironment environment, GygProduct.State product) {
        boolean ready = product.options().stream().anyMatch(o -> o.state() == OptionState.ENABLED && option(environment, product, o).ready());
        return ready ? new ReadinessReport(true, List.of())
                : new ReadinessReport(false, List.of(issue("NO_ENABLED_READY_OPTION", "options", "Enable at least one fully configured option first")));
    }

    public static ReadinessReport product(ChannelEnvironment environment, ProductView product) {
        boolean ready = product.options().stream().anyMatch(o -> o.state() == OptionState.ENABLED && option(environment, product, o).ready());
        return ready ? new ReadinessReport(true, List.of())
                : new ReadinessReport(false, List.of(issue("NO_ENABLED_READY_OPTION", "options", "Enable at least one fully configured option first")));
    }

    /** Effective eligibility of the target after a transition; a pure function of the view, so replays agree. */
    public static EligibilityReport eligibility(ProductView view, UUID optionId) {
        var issues = new ArrayList<Issue>();
        if (optionId == null) {
            boolean sellable = view.options().stream().anyMatch(o -> lifecycle(view.environment(), view.state(), o.state()) && option(view.environment(), view, o).ready());
            if (!sellable) issues.add(issue("PRODUCT_NOT_SELLABLE", "state", "No option of this product is enabled, ready and sellable"));
        } else {
            var option = view.options().stream().filter(o -> o.id().equals(optionId)).findFirst().orElse(null);
            if (option == null) issues.add(issue("OPTION_NOT_FOUND", "optionId", "Option not found in this product"));
            else {
                if (!lifecycle(view.environment(), view.state(), option.state()))
                    issues.add(issue("OPTION_NOT_SELLABLE", "state", view.state() == ProductState.ENABLED
                            ? "The option is not enabled" : "Effective sales also require the product to be enabled"));
                issues.addAll(option(view.environment(), view, option).issues());
            }
        }
        return new EligibilityReport(issues.isEmpty(), List.copyOf(issues));
    }

    private static Issue issue(String code, String field, String message) { return new Issue(code, field, message); }
}
