package com.example.demo.geography;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Unit tests for {@link Polygon#overlaps(Polygon)} — the geometry behind the no-overlap guards. */
class PolygonTest {

    @Test
    void disjointOutlinesDoNotOverlap() {
        assertThat(Polygon.box(0, 0, 1, 1).overlaps(Polygon.box(2, 2, 3, 3))).isFalse();
        assertThat(Polygon.box(2, 2, 3, 3).overlaps(Polygon.box(0, 0, 1, 1))).isFalse();
    }

    @Test
    void partialOverlapIsDetected() {
        assertThat(Polygon.box(0, 0, 2, 2).overlaps(Polygon.box(1, 1, 3, 3))).isTrue();
        assertThat(Polygon.box(1, 1, 3, 3).overlaps(Polygon.box(0, 0, 2, 2))).isTrue();
    }

    @Test
    void containmentIsOverlapInBothDirections() {
        assertThat(Polygon.box(0, 0, 10, 10).overlaps(Polygon.box(4, 4, 6, 6))).isTrue();
        assertThat(Polygon.box(4, 4, 6, 6).overlaps(Polygon.box(0, 0, 10, 10))).isTrue();
    }

    @Test
    void aPlusShapeCrossingWithNoVertexInsideIsDetected() {
        // wide flat bar x tall thin bar: every vertex of each lies outside the other; only edges cross
        Polygon flat = Polygon.box(1, 0, 2, 3);
        Polygon tall = Polygon.box(0, 1, 3, 2);
        assertThat(flat.overlaps(tall)).isTrue();
        assertThat(tall.overlaps(flat)).isTrue();
    }

    @Test
    void identicalRingsOverlap() {
        assertThat(Polygon.box(0, 0, 1, 1).overlaps(Polygon.box(0, 0, 1, 1))).isTrue();
    }
}
