package com.example.demo.email.application;

import com.example.demo.email.domain.template.EmailTemplateKind;
import com.example.demo.email.domain.template.EmailTemplateRepository;
import com.example.demo.email.domain.template.EmailTemplateSaved;
import com.example.demo.email.domain.template.TemplateCopy;
import com.example.demo.email.domain.template.defaults.EmailTemplateDefaults;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * The copy in force for each mail — the admin's override where one exists, the built-in default where it does
 * not. The one place that decision is made, so no caller has to know whether a row exists.
 *
 * <p>Cached because it is read on every send and written about once a quarter, and evicted on
 * {@link EmailTemplateSaved} rather than by a TTL: an admin who fixes a typo expects the next mail to carry the
 * fix, and a time-based cache would make that "some time in the next few minutes". {@code AFTER_COMMIT}, so a
 * rolled-back edit never evicts.
 */
@Component
public class TemplateStore {

    private final EmailTemplateRepository templates;
    private final Map<EmailTemplateKind, TemplateCopy> cache = new ConcurrentHashMap<>();

    public TemplateStore(EmailTemplateRepository templates) {
        this.templates = templates;
    }

    /**
     * The copy to render {@code kind} with. Never empty and never throws: a mail always has words, because the
     * default is always there behind the override.
     */
    public TemplateCopy inForce(EmailTemplateKind kind) {
        return cache.computeIfAbsent(kind, k -> templates.findByKind(k)
                .map(template -> template.copy())
                .orElseGet(() -> EmailTemplateDefaults.forKind(k)));
    }

    @TransactionalEventListener
    void on(EmailTemplateSaved event) {
        cache.remove(event.kind());
    }

    /** Drops the whole cache — for a delete (back to defaults) and for tests. */
    public void evictAll() {
        cache.clear();
    }
}
