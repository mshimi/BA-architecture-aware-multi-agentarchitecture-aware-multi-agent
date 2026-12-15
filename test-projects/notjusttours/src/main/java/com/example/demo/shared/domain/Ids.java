package com.example.demo.shared.domain;

import java.security.SecureRandom;
import java.util.UUID;

/**
 * Id factory for new aggregates: {@link #newId()} mints a <strong>UUIDv7</strong> — a 48-bit
 * millisecond timestamp followed by random bits (RFC 9562). Time-ordered ids keep B-tree inserts on the
 * high-write tables (bookings, rides, orders, journal entries, notifications) appending near the right
 * edge of the index instead of splashing random pages the way v4 does.
 *
 * <p>Still a plain {@link UUID} — no column, mapping or serialization change anywhere; v4 and v7 ids
 * coexist freely in the same table. Existing rows are never migrated; low-write aggregates may keep
 * calling {@code UUID.randomUUID()}. Uniqueness: 74 random bits per millisecond — collision-safe at any
 * rate this application will see.
 */
public final class Ids {

    private static final SecureRandom RANDOM = new SecureRandom();

    private Ids() {
    }

    /** A new time-ordered UUIDv7. */
    public static UUID newId() {
        byte[] random = new byte[10];
        RANDOM.nextBytes(random);

        long timestamp = System.currentTimeMillis() & 0xFFFF_FFFF_FFFFL; // 48 bits
        long randA = ((random[0] & 0x0FL) << 8) | (random[1] & 0xFFL);   // 12 bits

        long msb = (timestamp << 16) | 0x7000L | randA;                  // ts | version 7 | rand_a

        long randB = 0;
        for (int i = 2; i < 10; i++) {
            randB = (randB << 8) | (random[i] & 0xFFL);
        }
        long lsb = (randB & 0x3FFF_FFFF_FFFF_FFFFL) | Long.MIN_VALUE;    // variant 10 | rand_b (62 bits)

        return new UUID(msb, lsb);
    }
}
