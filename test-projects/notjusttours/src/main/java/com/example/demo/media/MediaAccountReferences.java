package com.example.demo.media;

import java.util.Set;
import java.util.UUID;

/** Read-only account ownership checks across stored and staged media. */
public interface MediaAccountReferences {

    /**
     * Return requested account IDs that own stored or staged media.
     * Query failures must propagate; an empty result must mean no references.
     */
    Set<UUID> findOwners(Set<UUID> accountIds);
}
