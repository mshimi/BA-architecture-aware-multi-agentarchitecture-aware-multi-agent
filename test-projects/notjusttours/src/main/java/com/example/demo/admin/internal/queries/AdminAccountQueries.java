package com.example.demo.admin.internal.queries;

import com.example.demo.admin.internal.queries.views.AdminRow;
import com.example.demo.shared.Page;
import com.example.demo.shared.annotations.Queries;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

/**
 * The console's read of the administrators: a filtered, sorted, paged list and a single record. Public within the
 * module for the web layer; not part of the module's public API — nothing outside {@code admin} lists staff.
 */
@Queries
@Transactional(readOnly = true)
public class AdminAccountQueries {

    private final AdminReadRepository admins;

    AdminAccountQueries(AdminReadRepository admins) {
        this.admins = admins;
    }

    public Page<AdminRow> search(AdminSearch search) {
        String pattern = search.query() == null ? null : "%" + search.query().toLowerCase() + "%";
        org.springframework.data.domain.Page<com.example.demo.admin.internal.domain.admin.Admin> found =
                admins.search(pattern, search.status(), PageRequest.of(search.page(), search.size(), sortOf(search.sort())));
        return new Page<>(found.getContent().stream().map(AdminRow::from).toList(),
                search.page(), search.size(), found.getTotalElements());
    }

    public Optional<AdminRow> byId(UUID userId) {
        return admins.findById(userId).map(AdminRow::from);
    }

    /** Every order ends on the id, so paging is deterministic whatever ties the chosen key has. */
    private static Sort sortOf(AdminSearch.Sort sort) {
        return switch (sort) {
            case NAME_ASC -> Sort.by(Sort.Order.asc("displayName"), Sort.Order.asc("email"), Sort.Order.asc("userId"));
            case EMAIL_ASC -> Sort.by(Sort.Order.asc("email"), Sort.Order.asc("userId"));
            case CREATED_DESC -> Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("userId"));
            case CREATED_ASC -> Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("userId"));
        };
    }
}
