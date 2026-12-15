package com.example.demo.iam;

/** Retention of expired cleanup selections only; account data and audit evidence are not removed. */
public interface CleanupSelectionRetention {

    /**
     * Remove at most 1,000 item results and their empty selection header in a separate transaction.
     * Locked selections are skipped. Returns the number of rows removed; safe to call repeatedly.
     */
    int removeExpiredBatch();
}
