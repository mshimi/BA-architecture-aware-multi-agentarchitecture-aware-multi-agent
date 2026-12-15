package com.example.demo.credit.internal.infrastructure;

import com.example.demo.credit.internal.domain.CreditAccountEvent;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** The Spring Data machinery behind the account-event rows — reached only through the adapter. */
interface AccountEventJpa extends JpaRepository<CreditAccountEvent, UUID> {

    List<CreditAccountEvent> findByAccountIdOrderByOccurredAtDesc(UUID accountId, Pageable page);
}
