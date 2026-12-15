package com.example.demo.content.internal.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.application.ResetPageContentUseCase;
import com.example.demo.content.internal.application.SavePageContentUseCase;
import com.example.demo.content.internal.domain.pages.homepage.Hero;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * The content version has to hold still while content does, and move as soon as it changes — a version that drifts on
 * its own would send every client to refetch, and one that fails to move would strand them on stale copies.
 *
 * <p>{@code recompute()} is called directly rather than by publishing an event, and not through the listener method
 * either. {@code @ApplicationModuleListener} is async and after-commit, so the proxy would hand the work to another
 * thread in a fresh transaction — which cannot see this test's uncommitted content, and would not have finished by
 * the time the assertion runs. What is under test is the recompute; that the event is published at all is
 * {@code ContentEventIntegrationTest}'s job.
 */
@SpringBootTest
@Transactional
class ContentVersionHolderIntegrationTest {

    @Autowired
    ContentVersionHolder holder;

    @Autowired
    SavePageContentUseCase save;

    @Autowired
    ResetPageContentUseCase reset;

    @Test
    void reportsAVersionOnceTheApplicationIsReady() {
        // Seeded by the ApplicationReadyEvent hook, so the very first request already carries the header.
        assertThat(holder.version()).matches("[0-9a-f]{16}");
    }

    @Test
    void recomputingUnchangedContentLeavesTheVersionAlone() {
        // Sync to what the database actually holds first: another test in this class may have left the singleton
        // holding a version for content its own rollback has since undone.
        holder.recompute();
        String before = holder.version();

        holder.recompute();

        assertThat(holder.version()).isEqualTo(before);
    }

    @Test
    void hidingASectionMovesTheVersion() {
        holder.recompute();
        String before = holder.version();

        save.replaceSections("home", List.of(hidden(Hero.defaults())), UUID.randomUUID());
        holder.recompute();

        assertThat(holder.version()).isNotEqualTo(before);
    }

    /**
     * Resetting a page <em>deletes</em> its row, and the version has to follow it back to the defaults that are now
     * served again. This is the case a {@code max(updated_at)} version could not express: the newest timestamp in the
     * table goes backwards on a delete, so the version would land on a value clients already held and they would
     * never refetch. A fingerprint of what is served has no such direction to go wrong in — it simply returns to
     * what the defaults hash to.
     */
    @Test
    void resettingAPageReturnsTheVersionToTheDefaults() {
        holder.recompute();
        String defaults = holder.version();

        save.replaceSections("home", List.of(hidden(Hero.defaults())), UUID.randomUUID());
        holder.recompute();
        assertThat(holder.version()).isNotEqualTo(defaults);

        reset.reset("home");
        holder.recompute();

        assertThat(holder.version()).isEqualTo(defaults);
    }

    /** The same hero, switched off — so the storefront view of the page genuinely differs. */
    private static Hero hidden(Hero hero) {
        return new Hero(hero.key(), false, hero.background(), hero.eyebrow(), hero.headline(), hero.subheadline(),
                hero.highlights());
    }
}
