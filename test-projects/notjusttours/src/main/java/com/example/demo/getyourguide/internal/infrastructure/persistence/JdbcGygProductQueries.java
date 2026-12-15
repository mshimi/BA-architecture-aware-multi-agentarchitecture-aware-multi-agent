package com.example.demo.getyourguide.internal.infrastructure.persistence;

import com.example.demo.getyourguide.internal.application.usecases.SalesReadiness;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract;

import com.example.demo.getyourguide.internal.queries.GygProductQueries;
import com.example.demo.getyourguide.internal.domain.product.ProductState;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.Map;
import java.util.UUID;
import java.util.Optional;
import java.util.Objects;
import java.util.List;
import com.example.demo.getyourguide.internal.domain.product.GygProduct;
import com.example.demo.getyourguide.internal.domain.product.OptionConfiguration;
import com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy;
import com.example.demo.getyourguide.internal.domain.product.pricing.RetailPricingPolicy;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Small SQL projection over the existing owner documents; the option index is not a separate aggregate. */
@Repository
class JdbcGygProductQueries implements GygProductQueries {
    private final JdbcTemplate jdbc;
    private final GygSnapshotCodec codec = new GygSnapshotCodec();

    JdbcGygProductQueries(DataSource dataSource) { jdbc = new JdbcTemplate(dataSource); }

    @Override
    @Transactional(readOnly = true)
    public Optional<Details> find(ChannelEnvironment environment, UUID productId) {
        Objects.requireNonNull(environment, "Environment is required");
        Objects.requireNonNull(productId, "Product ID is required");
        return jdbc.query("select version, snapshot::text from gyg_domain_products where environment = ? and id = ?",
                (rs, index) -> {
                    var saved = codec.read(rs.getString("snapshot"), GygProduct.State.class);
                    var options = saved.options().stream().map(option -> new OptionDetails(option.id(),
                            option.supplierProductId() == null ? null : option.supplierProductId().value(),
                            option.title(), option.description(), option.state(), option.configurationRevision(), option.mapping(),
                            option.remoteOption() == null ? null : option.remoteOption().optionId(),
                            option.remoteConnectionState(), configuration(option.configuration()),
                            SalesReadiness.option(saved.environment(), saved, option))).toList();
                    return new Details(saved.id(), rs.getLong("version"), saved.environment(), saved.state(), saved.content(),
                            saved.remoteActivity() == null ? null : saved.remoteActivity().activityId(), saved.audit(), options,
                            productReadiness(saved));
                }, environment.name(), productId).stream().findFirst();
    }

    /** Enable-readiness of the product plus the channel policy of its environment, so the console can explain a disabled button. */
    private static UseCaseContract.ReadinessReport productReadiness(GygProduct.State saved) {
        return SalesReadiness.product(saved.environment(),saved);
    }

    private static ConfigurationSummary configuration(OptionConfiguration config) {
        if (config == null) return null;
        var restricted = config.schedule() instanceof OptionSchedulePolicy.RestrictSourceDepartures value ? value : null;
        return new ConfigurationSummary(config.schedule() == null ? null : restricted == null ? "INHERIT_SOURCE" : "RESTRICT_SOURCE",
                restricted == null ? List.of() : restricted.startTimes().stream().sorted().toList(),
                restricted == null ? List.of() : restricted.dateRanges(),
                config.pricing() == null ? null : config.pricing() instanceof RetailPricingPolicy.Managed ? "MANAGED" : "FROM_SOURCE",
                config.attendance() != null, config.ticketing() != null, config.inventory() != null, config.bookingTerms() != null, pricing(config.pricing()),config.ticketing()==null?null:config.ticketing().fromCatalog()?"FROM_CATALOG":"MANUAL");
    }

    private static PricingDetails pricing(RetailPricingPolicy policy) {
        if (policy instanceof RetailPricingPolicy.Managed managed)
            return new PricingDetails(managed.currency().name(), managed.prices().stream().map(price ->
                    new PriceDetails(price.category().name(), price.unitPrice().amount().toPlainString(), price.participantTier())).toList(),null,null,null);
        if (policy instanceof RetailPricingPolicy.FromSource source)
            return new PricingDetails(source.currency().name(),List.of(),source.markupPercentage(),source.adjustmentMethod().name(),source.roundingMode().name());
        return null;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page list(Query query) {
        String environment = query.environment() == null ? null : query.environment().name();
        String filter = " where (cast(? as varchar) is null or environment = ?)";
        long total = jdbc.queryForObject("select count(*) from gyg_domain_products" + filter,
                Long.class, environment, environment);
        var items = jdbc.query("""
                select id, environment, state, remote_activity_id,
                       jsonb_build_object('title', snapshot #> '{content,title}')::text as title_json,
                       case when jsonb_typeof(snapshot->'options') = 'array'
                            then jsonb_array_length(snapshot->'options') else 0 end as option_count,
                       (snapshot #>> '{audit,createdAt}')::timestamptz as created_at
                from gyg_domain_products
                """ + filter + " order by created_at desc nulls last, id, environment limit ? offset ?",
                (rs, index) -> {
                    var title = codec.read(rs.getString("title_json"), Title.class).title();
                    var created = rs.getTimestamp("created_at");
                    return new Summary(rs.getObject("id", UUID.class),
                            ChannelEnvironment.valueOf(rs.getString("environment")),
                            ProductState.valueOf(rs.getString("state")),
                            title == null ? new Translated<>(Map.of()) : title,
                            rs.getInt("option_count"), created == null ? null : created.toInstant(),
                            rs.getObject("remote_activity_id", Long.class));
                }, environment, environment, query.size(), (long) query.page() * query.size());
        return new Page(items, total, query.page(), query.size());
    }

    private record Title(Translated<String> title) {}
}
