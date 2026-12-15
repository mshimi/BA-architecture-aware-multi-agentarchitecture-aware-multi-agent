package com.example.demo.credit.internal.infrastructure;

import com.example.demo.credit.internal.domain.CreditMovement;
import com.example.demo.credit.internal.domain.CustomerCreditAccount;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** The Spring Data machinery behind the account port — never used directly by anything but the adapter. */
interface AccountJpa extends JpaRepository<CustomerCreditAccount, UUID> {

    Optional<CustomerCreditAccount> findByCustomerId(UUID customerId);

    /**
     * Accounts holding goodwill that has lapsed — the expiry sweep's work list.
     *
     * <p>Held lots are excluded here as well as in the aggregate: a lot promised to a live checkout is not
     * work for this sweep, and pulling its account in only to skip it is wasted load.
     *
     * <p><strong>Blocked accounts are left alone.</strong> A freeze is our act, and while it holds the
     * customer cannot spend a gift to save it from lapsing — taking it anyway would be confiscating money
     * because of a door we shut. Note what this does <em>not</em> do: it does not stop the clock. A lot whose
     * date passed during a long freeze is expirable the moment the account is unblocked, and pausing the
     * expiry properly needs to know when the freeze began. That is a product decision, not a query.
     */
    @Query("""
            select distinct a.customerId from CustomerCreditAccount a join a.lots l
            where a.status = com.example.demo.credit.internal.domain.CustomerCreditAccountStatus.USABLE
              and l.state = com.example.demo.credit.internal.domain.LotState.OPEN
              and l.expiresAt is not null and l.expiresAt <= :now
              and l.held.amount = 0
            """)
    List<UUID> customersWithExpiredGoodwill(@Param("now") Instant now);
}

