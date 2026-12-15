package com.example.demo.iam.internal.application.cleanup;

import com.example.demo.iam.UnverifiedAccountCleanupParticipant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

/**
 * Combines business-record protections only.
 * An empty reason set does not replace IAM identity, time-window or locking checks.
 */
@Service
public class CleanupProtectionChecks {

    private static final Set<String> REQUIRED_MODULES = Set.of(
            "admin", "analytics", "cart", "credit", "customer", "favorites",
            "fulfilment", "media", "promocode", "pushnotification", "review", "support");
    private static final Pattern MODULE_ID = Pattern.compile("[a-z][a-z0-9_]{0,63}");
    private static final Pattern REASON_CODE = Pattern.compile("[A-Z][A-Z0-9_]{0,63}");

    private final List<UnverifiedAccountCleanupParticipant> participants;

    public CleanupProtectionChecks(List<UnverifiedAccountCleanupParticipant> participants) {
        this.participants = List.copyOf(participants);
    }

    @Transactional(readOnly = true, timeout = 5)
    public Map<UUID, Set<String>> blockingReasons(Set<UUID> accountIds) {
        Set<UUID> ids = Set.copyOf(accountIds);
        if (ids.size() > 1000) {
            throw new IllegalArgumentException("Check at most 1000 accounts per batch.");
        }
        var checks = validatedParticipants();
        if (ids.isEmpty()) return Map.of();

        Map<UUID, Set<String>> combined = new HashMap<>();
        ids.forEach(id -> combined.put(id, new HashSet<>()));
        for (var entry : checks.entrySet()) {
            String module = entry.getKey();
            Map<UUID, Set<String>> result = entry.getValue().blockingReasons(ids);
            if (result == null || !result.keySet().equals(ids)) {
                throw new IllegalStateException(
                        "Cleanup check returned incomplete account coverage: " + module);
            }
            for (UUID id : ids) {
                Set<String> reasons = result.get(id);
                if (reasons == null) {
                    throw new IllegalStateException(
                            "Cleanup check returned missing reasons: " + module);
                }
                for (String reason : reasons) {
                    if (reason == null || !REASON_CODE.matcher(reason).matches()) {
                        throw new IllegalStateException(
                                "Cleanup check returned an invalid reason code: " + module);
                    }
                }
                combined.get(id).addAll(reasons);
            }
        }
        combined.replaceAll((id, reasons) -> Set.copyOf(reasons));
        return Map.copyOf(combined);
    }

    /** Called only after IAM holds the account locks and every final check passed. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteSignupData(UUID accountId) {
        validatedParticipants().values().forEach(participant -> participant.deleteSignupData(accountId));
    }

    private Map<String, UnverifiedAccountCleanupParticipant> validatedParticipants() {
        Map<String, UnverifiedAccountCleanupParticipant> checks = new TreeMap<>();
        for (var participant : participants) {
            String module = participant.moduleId();
            if (module == null || !MODULE_ID.matcher(module).matches()) {
                throw new IllegalStateException("Cleanup check has an invalid module identifier.");
            }
            if (checks.putIfAbsent(module, participant) != null) {
                throw new IllegalStateException("Duplicate cleanup check: " + module);
            }
        }
        Set<String> missing = new TreeSet<>(REQUIRED_MODULES);
        missing.removeAll(checks.keySet());
        if (!missing.isEmpty()) {
            throw new IllegalStateException("Required cleanup checks are missing: " + missing);
        }
        return checks;
    }
}
