package com.example.demo.email.infrastructure;

import com.example.demo.email.domain.template.EmailTemplate;
import com.example.demo.email.domain.template.EmailTemplateKind;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data over {@link EmailTemplate} — keyed by the kind, which is the id. */
interface EmailTemplateJpaRepository extends JpaRepository<EmailTemplate, EmailTemplateKind> {
}
