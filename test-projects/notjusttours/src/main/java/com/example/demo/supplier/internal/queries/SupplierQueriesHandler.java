package com.example.demo.supplier.internal.queries;

import com.example.demo.shared.Page;
import com.example.demo.shared.annotations.Queries;
import com.example.demo.supplier.ServiceType;
import com.example.demo.supplier.SupplierQueries;
import com.example.demo.supplier.SupplierSearch;
import com.example.demo.supplier.SupplierStatus;
import com.example.demo.supplier.SupplierView;
import com.example.demo.supplier.internal.domain.supplier.CompanyDetails;
import com.example.demo.supplier.internal.domain.supplier.CompanyProfile;
import com.example.demo.supplier.internal.domain.supplier.Supplier;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Read-side handler implementing {@link SupplierQueries}. The (small) supplier set is loaded whole and
 * filtered / sorted / paginated in memory, then each row is mapped to a {@link SupplierView.Summary} or
 * {@link SupplierView.Detail}. {@code isActiveSupplier} stays a cheap scalar lookup.
 */
@Queries
class SupplierQueriesHandler implements SupplierQueries {

    private final SupplierReadRepository suppliers;

    SupplierQueriesHandler(SupplierReadRepository suppliers) {
        this.suppliers = suppliers;
    }

    @Override
    public Optional<Boolean> isActiveSupplier(UUID supplierId) {
        if (supplierId == null) {
            return Optional.empty();
        }
        return suppliers.findStatusById(supplierId)
                .map(status -> status == SupplierStatus.ACTIVE);
    }

    @Override
    public boolean isActiveSupplierWithService(UUID supplierId, ServiceType service) {
        if (supplierId == null || service == null) {
            return false;
        }
        return suppliers.findById(supplierId)
                .map(s -> s.status() == SupplierStatus.ACTIVE && s.services().contains(service))
                .orElse(false);
    }

    @Override
    public Optional<SupplierView.Summary> supplierSummary(UUID id) {
        return suppliers.findById(id).map(SupplierQueriesHandler::toSummary);
    }

    @Override
    public Optional<SupplierView.Detail> supplier(UUID id) {
        return suppliers.findById(id).map(SupplierQueriesHandler::toDetail);
    }

    @Override
    public List<SupplierView.Summary> summariesByIds(Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return suppliers.findByIdIn(Set.copyOf(ids)).stream()
                .map(SupplierQueriesHandler::toSummary)
                .toList();
    }

    @Override
    public List<SupplierView.Summary> selectable(ServiceType service) {
        return suppliers.findByStatusAndValidatedTrue(SupplierStatus.ACTIVE).stream()
                .filter(s -> service == null || s.services().contains(service))
                .sorted(Comparator.comparing(s -> s.profile().companyName(), String.CASE_INSENSITIVE_ORDER))
                .map(SupplierQueriesHandler::toSummary)
                .toList();
    }

    @Override
    public Page<SupplierView> search(SupplierSearch criteria, boolean detailed) {
        SupplierSearch c = criteria != null ? criteria
                : new SupplierSearch(null, null, null, null, null, false, 0, 0);
        String query = c.query() == null ? "" : c.query().trim().toLowerCase(Locale.ROOT);
        SupplierSearch.Sort sort = c.sort() != null ? c.sort() : SupplierSearch.Sort.COMPANY_NAME;

        List<Supplier> matched = suppliers.findAll().stream()
                .filter(s -> c.status() == null || s.status() == c.status())
                .filter(s -> c.validated() == null || s.isValidated() == c.validated())
                .filter(s -> c.service() == null || s.services().contains(c.service()))
                .filter(s -> query.isEmpty() || matches(s, query))
                .sorted(comparator(sort, c.desc()))
                .toList();

        int page = Math.max(0, c.page());
        int size = c.size() <= 0 ? 20 : Math.min(c.size(), 100);
        int from = Math.min(page * size, matched.size());
        int to = Math.min(from + size, matched.size());
        List<SupplierView> items = matched.subList(from, to).stream()
                .<SupplierView>map(s -> detailed ? toDetail(s) : toSummary(s))
                .toList();
        return new Page<>(items, page, size, matched.size());
    }

    private static boolean matches(Supplier s, String query) {
        CompanyProfile p = s.profile();
        return s.slug().toLowerCase(Locale.ROOT).contains(query)
                || p.companyName().toLowerCase(Locale.ROOT).contains(query)
                || p.reservationEmail().toLowerCase(Locale.ROOT).contains(query);
    }

    private static Comparator<Supplier> comparator(SupplierSearch.Sort sort, boolean desc) {
        Comparator<Supplier> base = switch (sort) {
            case COMPANY_NAME -> Comparator.comparing(s -> s.profile().companyName(), String.CASE_INSENSITIVE_ORDER);
            case CREATED_AT -> Comparator.comparing(Supplier::createdAt);
        };
        return desc ? base.reversed() : base;
    }

    private static SupplierView.Summary toSummary(Supplier s) {
        return new SupplierView.Summary(
                s.id(), s.slug(), s.profile().companyName(), s.profile().country(),
                s.details().logoImageId(), s.status(), s.isValidated(), s.services());
    }

    private static SupplierView.Detail toDetail(Supplier s) {
        CompanyProfile p = s.profile();
        CompanyDetails d = s.details();
        List<SupplierView.PayoutView> payouts = s.payouts().stream()
                .map(pd -> new SupplierView.PayoutView(
                        pd.accountHolderName(), pd.ibanMasked(), pd.bicSwift(), pd.bankName(),
                        pd.bankCountry(), pd.currency()))
                .toList();
        SupplierView.AddressView address = new SupplierView.AddressView(
                d.address().line1(), d.address().line2(), d.address().city(), d.address().postalCode());
        return new SupplierView.Detail(
                s.id(), s.slug(), p.companyName(), p.reservationEmail(), p.ownerEmail(), p.phone(), p.country(),
                p.description(), s.isValidated(), s.validatedAt(), s.validatedBy(), s.status(), s.suspensionNote(),
                s.signupFlow(), s.services(), payouts, d.vatNumber(), d.registrationNumber(), address,
                d.websiteURL(), d.logoImageId(), s.createdAt(), s.updatedAt(), s.createdBy());
    }
}
