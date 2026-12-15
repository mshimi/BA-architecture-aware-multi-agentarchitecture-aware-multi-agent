package com.example.demo.customer.internal.queries;

import com.example.demo.customer.CustomerQueries;
import com.example.demo.customer.internal.queries.views.CustomerRow;
import com.example.demo.shared.Page;
import com.example.demo.shared.annotations.Queries;
import java.util.Optional;
import java.util.UUID;

/**
 * The admin read facade for customers, beside the audience-neutral {@link CustomerQueries}.
 *
 * <p>Kept separate, and <strong>module-internal</strong>, for two different reasons. Shape: the back-office list
 * pages with a total and filters on two dozen criteria, where {@code CustomerQueries} answers single-customer
 * questions by id for other modules. Exposure: {@code CustomerQueries} is this module's published API and
 * carries only what a caller needs to prefill a booking field or check a send permission, whereas this returns
 * the whole profile row including the consent provenance and the free-text notes. That is right for the admin
 * console and wrong for another module to reach for, so it stays behind {@code internal}.
 */
@Queries
public class AdminCustomerQueries {

    private final AdminCustomerJooqRepository customers;

    AdminCustomerQueries(AdminCustomerJooqRepository customers) {
        this.customers = customers;
    }

    /** A page of customers matching the search, in the order it asked for, with the total across all pages. */
    public Page<CustomerRow> search(AdminCustomerSearch search) {
        return customers.search(search);
    }

    /**
     * One customer by account id, or empty when no profile exists for it.
     *
     * <p>Empty is an ordinary answer, not an error: provisioning runs asynchronously off
     * {@code IamEvent.UserRegistered}, so an account that registered moments ago legitimately has no profile row
     * yet.
     */
    public Optional<CustomerRow> byId(UUID userId) {
        return customers.byId(userId);
    }
}
