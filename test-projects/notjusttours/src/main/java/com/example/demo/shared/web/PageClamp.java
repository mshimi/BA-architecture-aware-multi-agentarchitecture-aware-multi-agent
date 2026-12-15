package com.example.demo.shared.web;

/**
 * The one paging policy for list endpoints (CC-3): a raw client-supplied {@code page}/{@code size} is
 * clamped, never trusted. {@code size} without a ceiling is a denial-of-service shape — one request
 * asking for two million rows materialises them all — and before this helper each module either copied
 * the clamp by hand (transfers, excursionref) or forgot it entirely.
 *
 * <p>Semantics match the two hand-written originals exactly, so adopting it is behavior-preserving for
 * every legitimate request: page floors at 0; a non-positive size falls back to {@value #DEFAULT_SIZE};
 * anything above {@value #MAX_SIZE} is cut to it.
 */
public final class PageClamp {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    private PageClamp() {
    }

    /** The page index actually used: never negative. */
    public static int page(int rawPage) {
        return Math.max(0, rawPage);
    }

    /** The page size actually used: {@value #DEFAULT_SIZE} when non-positive, at most {@value #MAX_SIZE}. */
    public static int size(int rawSize) {
        return rawSize <= 0 ? DEFAULT_SIZE : Math.min(rawSize, MAX_SIZE);
    }
}
