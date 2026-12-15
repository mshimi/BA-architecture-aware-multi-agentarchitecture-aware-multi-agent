package com.example.demo.email.infrastructure;

import com.example.demo.email.domain.template.EmailTemplate;
import com.example.demo.email.domain.template.EmailTemplateKind;
import com.example.demo.email.domain.template.EmailTemplateRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** Binds the domain port to Spring Data; the aggregate's events are published by {@code save}. */
@Repository
class EmailTemplateRepositoryAdapter implements EmailTemplateRepository {

    private final EmailTemplateJpaRepository templates;

    EmailTemplateRepositoryAdapter(EmailTemplateJpaRepository templates) {
        this.templates = templates;
    }

    @Override
    public Optional<EmailTemplate> findByKind(EmailTemplateKind kind) {
        return templates.findById(kind);
    }

    @Override
    public List<EmailTemplate> findAll() {
        return templates.findAll();
    }

    @Override
    public void save(EmailTemplate template) {
        templates.save(template);
    }

    @Override
    public void delete(EmailTemplateKind kind) {
        templates.deleteById(kind);
    }
}
