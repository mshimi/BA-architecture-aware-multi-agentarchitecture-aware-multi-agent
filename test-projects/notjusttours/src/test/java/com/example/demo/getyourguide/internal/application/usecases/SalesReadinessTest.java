package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.attendance.Attendance;
import com.example.demo.getyourguide.internal.domain.product.pricing.RetailPricingPolicy;
import com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class SalesReadinessTest {
    static final UUID ACTOR = UUID.randomUUID();
    static final Instant NOW = Instant.parse("2026-09-14T10:00:00Z");
    static final Translated<String> EMPTY = new Translated<>(Map.of());

    @Test void lifecycleAcceptsEnabledEverywhereAndDraftsOnlyInTheSandbox() {
        for (var env : ChannelEnvironment.values()) {
            assertThat(SalesReadiness.lifecycle(env, ProductState.ENABLED, OptionState.ENABLED)).isTrue();
            assertThat(SalesReadiness.lifecycle(env, ProductState.DISABLED, OptionState.ENABLED)).isFalse();
            assertThat(SalesReadiness.lifecycle(env, ProductState.ENABLED, OptionState.DISABLED)).isFalse();
            assertThat(SalesReadiness.lifecycle(env, ProductState.ARCHIVED, OptionState.ENABLED)).isFalse();
            assertThat(SalesReadiness.lifecycle(env, ProductState.DRAFT, OptionState.DRAFT)).isEqualTo(env == ChannelEnvironment.SANDBOX);
            assertThat(SalesReadiness.lifecycle(env, ProductState.ENABLED, OptionState.DRAFT)).isEqualTo(env == ChannelEnvironment.SANDBOX);
        }
    }

    @Test void everyMissingSectionIsNamedAndTicketingShapeFollowsThePackage() {
        var shared = new ExcursionMapping(UUID.randomUUID(), meeting());
        assertThat(SalesReadiness.configured(shared, null).issues()).extracting(Issue::code)
                .containsExactly("ATTENDANCE_MISSING", "SCHEDULE_MISSING", "PRICING_MISSING", "INVENTORY_MISSING", "TICKETING_MISSING");
        var groupOnShared = configured(new TicketingPolicy.Group(new QuantityRange(1, 8), new QuantityRange(1, 1), false));
        assertThat(SalesReadiness.configured(shared, groupOnShared).issues()).extracting(Issue::code).containsExactly("TICKETING_SHAPE");
        assertThat(SalesReadiness.configured(shared, configured(new TicketingPolicy.Individual(List.of(), new QuantityRange(1, 20), false))).issues())
                .extracting(Issue::code).containsExactly("TICKETING_SHAPE");
        assertThat(SalesReadiness.configured(shared, configured(individual())).ready()).isTrue();
        var privateMapping = new ExcursionMapping(UUID.randomUUID(), meeting(), new PrivatePackage(8));
        assertThat(SalesReadiness.configured(privateMapping, configured(individual())).issues()).extracting(Issue::code).containsExactly("TICKETING_SHAPE");
        assertThat(SalesReadiness.configured(privateMapping, groupOnShared).ready()).isTrue();
    }

    @Test void discoveryGradeReadinessNeedsWordingAndAllowsConfiguredPrivatePackagesInProduction() {
        var privateMapping = new ExcursionMapping(UUID.randomUUID(), meeting(), new PrivatePackage(8));
        var group = configured(new TicketingPolicy.Group(new QuantityRange(1, 8), new QuantityRange(1, 1), false));
        var untitled = SalesReadiness.option(ChannelEnvironment.SANDBOX, ProductContent.empty(), EMPTY, privateMapping, group);
        assertThat(untitled.issues()).extracting(Issue::code).containsExactly("TITLE_MISSING");
        var parentTitle = new ProductContent(new Translated<>(Map.of(Language.ENGLISH, "Cairo")), EMPTY, List.of());
        assertThat(SalesReadiness.option(ChannelEnvironment.SANDBOX, parentTitle, EMPTY, privateMapping, group).ready()).isTrue();
        assertThat(SalesReadiness.option(ChannelEnvironment.PRODUCTION, parentTitle, EMPTY, privateMapping, group).issues())
                .isEmpty();
    }

    @Test void productReadinessAndEligibilityFollowTheEnabledReadyOption() {
        var product = product();
        var state = product.snapshot();
        assertThat(SalesReadiness.product(ChannelEnvironment.SANDBOX, state).issues()).extracting(Issue::code).containsExactly("NO_ENABLED_READY_OPTION");
        var option = state.options().getFirst().id();
        product.enableOptionSales(option, ACTOR, NOW);
        assertThat(SalesReadiness.product(ChannelEnvironment.SANDBOX, product.snapshot()).ready()).isTrue();
        var view = CreateProductHandler.view(product);
        assertThat(SalesReadiness.eligibility(view, option).eligible()).isTrue(); // sandbox draft product still sells
        // A sandbox draft option still passes the lifecycle test; only its missing section blocks it.
        assertThat(SalesReadiness.eligibility(view, state.options().get(1).id()).issues()).extracting(Issue::code).containsExactly("TICKETING_MISSING");
        var production = new ProductView(view.id(), view.version(), ChannelEnvironment.PRODUCTION, view.content(), view.state(), view.remoteActivity(), view.options());
        assertThat(SalesReadiness.eligibility(production, option).issues()).extracting(Issue::code).containsExactly("OPTION_NOT_SELLABLE");
        assertThat(SalesReadiness.eligibility(view, UUID.randomUUID()).issues()).extracting(Issue::code).containsExactly("OPTION_NOT_FOUND");
        assertThat(SalesReadiness.eligibility(view, null).eligible()).isTrue();
    }

    /** Two meeting-point options; the first fully configured, the second missing ticketing. */
    private static GygProduct product() {
        var product = GygProduct.createDraft(UUID.randomUUID(), ChannelEnvironment.SANDBOX,
                new ProductContent(new Translated<>(Map.of(Language.ENGLISH, "Cairo")), EMPTY, List.of()),
                List.of(new GygProduct.DraftOption(new ExcursionMapping(UUID.randomUUID(), meeting()), EMPTY, EMPTY),
                        new GygProduct.DraftOption(new ExcursionMapping(UUID.randomUUID(), meeting()), EMPTY, EMPTY)), ACTOR, NOW);
        int index = 0;
        for (var option : product.snapshot().options()) {
            product.configureOptionAttendance(option.id(), new Attendance.MeetingPoint("Marina"), ACTOR, NOW);
            product.configureOptionSchedule(option.id(), new OptionSchedulePolicy.InheritSourceDepartures(), ACTOR, NOW);
            product.configureOptionPricing(option.id(), new RetailPricingPolicy.FromSource(Currency.USD, BigDecimal.TEN, RoundingMode.CEILING,
                    RetailPricingPolicy.AdjustmentMethod.PROFIT_AFTER_COMMISSION), ACTOR, NOW);
            if (index++ == 0) product.configureOptionTicketing(option.id(), individual(), ACTOR, NOW);
            product.bindOptionInventory(option.id(), new InventoryBinding(UUID.randomUUID(), CapacityUnit.PERSON, CapacityConsumption.PER_PARTICIPANT), ACTOR, NOW);
        }
        return product;
    }
    private static DraftAttendance meeting() { return new DraftAttendance(DraftAttendance.Kind.MEETING_POINT, null, null); }
    private static TicketingPolicy.Individual individual() {
        return new TicketingPolicy.Individual(List.of(new CategoryDefinition(TicketCategory.ADULT, new AgeRange(13, 120), new QuantityRange(1, 20), SourceFare.ADULT)),
                new QuantityRange(1, 20), false);
    }
    private static OptionConfiguration configured(TicketingPolicy ticketing) {
        return new OptionConfiguration(new Attendance.MeetingPoint("Marina"), null, new OptionSchedulePolicy.InheritSourceDepartures(), ticketing,
                new RetailPricingPolicy.FromSource(Currency.USD, BigDecimal.TEN, RoundingMode.CEILING, RetailPricingPolicy.AdjustmentMethod.PROFIT_AFTER_COMMISSION),
                new InventoryBinding(UUID.randomUUID(), CapacityUnit.PERSON, CapacityConsumption.PER_PARTICIPANT), null, null);
    }
}
