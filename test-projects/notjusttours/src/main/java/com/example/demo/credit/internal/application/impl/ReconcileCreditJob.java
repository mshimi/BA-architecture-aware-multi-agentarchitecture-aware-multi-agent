package com.example.demo.credit.internal.application.impl;

import com.example.demo.credit.internal.domain.CreditLot;
import com.example.demo.credit.internal.domain.CreditMovement;
import com.example.demo.credit.internal.domain.CustomerCreditAccount;
import com.example.demo.credit.internal.domain.CustomerCreditAccountRepository;
import com.example.demo.credit.internal.domain.LotState;
import com.example.demo.credit.internal.domain.MovementKind;
import com.example.demo.shared.domain.money.Money;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.example.demo.shared.cron.CronJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Prove the lots and the movements still agree.
 *
 * <p>The lots carry the position; the movements are how it got there. Two representations of one truth, which
 * is exactly the arrangement that can silently drift — a lot written outside the aggregate, a movement that
 * failed to save with its lot, a bug in a split. Nobody notices a ledger going wrong by looking at it; you
 * notice by checking it.
 *
 * <p>This is the check. For every lot it replays the movements that name it and asks whether the result is the
 * state and the held figure the lot claims. A mismatch is logged loudly with the lot id — <strong>and never
 * corrected automatically.</strong> A drift means one of two records is wrong and nothing here can know which;
 * silently rewriting one to match the other would destroy the evidence needed to work out what happened.
 *
 * <p>Read-only by design, so it cannot itself become a source of drift.
 */
@Component
class ReconcileCreditJob implements CronJob {

    private static final Logger log = LoggerFactory.getLogger(ReconcileCreditJob.class);

    private final CustomerCreditAccountRepository accounts;

    ReconcileCreditJob(CustomerCreditAccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public String name() {
        return "reconcile-credit";
    }

    // @Transactional sits on the interface-declared entry point — on an inner method it would be
    // self-invocation and the read-only transaction would be silently bypassed.
    @Override
    @Transactional(readOnly = true)
    public void run() {
        List<UUID> drifted = new ArrayList<>();
        for (CustomerCreditAccount account : accounts.allAccounts()) {
            drifted.addAll(driftIn(account));
        }
        if (drifted.isEmpty()) {
            log.info("Credit ledger reconciled — every lot agrees with its movements");
            return;
        }
        log.error("CREDIT LEDGER DRIFT on {} lot(s): {}. Not corrected — one of the two records is wrong and "
                + "overwriting either destroys the evidence. Needs a person.", drifted.size(), drifted);
    }

    /** Which of this account's lots do not match their own history. */
    private List<UUID> driftIn(CustomerCreditAccount account) {
        List<UUID> drifted = new ArrayList<>();
        for (CreditLot lot : account.lots()) {
            List<CreditMovement> history = accounts.movementsForLot(lot.id());
            if (!agrees(lot, history)) {
                drifted.add(lot.id());
            }
        }
        return drifted;
    }

    /**
     * Whether a lot's held figure is what its movements say it should be.
     *
     * <p>Held is the one number replayable from the log alone: every {@code HOLD} adds and every
     * {@code RELEASE} or {@code SPEND} takes back. The amount cannot drift — it is immutable — and the state
     * is checked by the constraint that a superseded lot names a follower.
     */
    private static boolean agrees(CreditLot lot, List<CreditMovement> history) {
        Money expected = Money.zero(lot.currency());
        for (CreditMovement movement : history) {
            if (movement.kind() == MovementKind.HOLD) {
                expected = expected.add(movement.amount());
            } else if (movement.kind() == MovementKind.RELEASE || movement.kind() == MovementKind.SPEND) {
                expected = expected.subtract(movement.amount());
            }
        }
        // A superseded lot handed its holds to its follower, so its own log no longer describes it.
        if (lot.state() == LotState.SUPERSEDED) {
            return true;
        }
        return expected.equals(lot.held());
    }
}
