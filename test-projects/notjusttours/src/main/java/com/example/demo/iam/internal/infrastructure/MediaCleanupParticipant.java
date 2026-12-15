package com.example.demo.iam.internal.infrastructure;

import com.example.demo.iam.UnverifiedAccountCleanupParticipant;
import com.example.demo.media.MediaAccountReferences;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

@Component
public class MediaCleanupParticipant implements UnverifiedAccountCleanupParticipant {

    private final MediaAccountReferences references;

    public MediaCleanupParticipant(@Lazy MediaAccountReferences references) {
        this.references = references;
    }

    @Override
    public String moduleId() {
        return "media";
    }

    @Override
    public Map<UUID, Set<String>> blockingReasons(Set<UUID> accountIds) {
        Set<UUID> ids = Set.copyOf(accountIds);
        if (ids.isEmpty()) return Map.of();
        Set<UUID> owners = Set.copyOf(references.findOwners(ids));
        if (!ids.containsAll(owners)) {
            throw new IllegalStateException("Media lookup returned unexpected accounts.");
        }
        Map<UUID, Set<String>> reasons = new HashMap<>();
        ids.forEach(id -> reasons.put(id,
                owners.contains(id) ? Set.of("MEDIA_HISTORY") : Set.of()));
        return Map.copyOf(reasons);
    }

    @Override
    public void deleteSignupData(UUID accountId) {
        // Stored and staged uploads are protected; cleanup never deletes files.
    }
}
