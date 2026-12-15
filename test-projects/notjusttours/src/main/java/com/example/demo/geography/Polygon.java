package com.example.demo.geography;

import java.util.ArrayList;
import java.util.List;

/**
 * A city's drawn area as a value object — GEO REFACTOR: an ordered, immutable OPEN ring of
 * WGS-84 vertices (first ≠ last; drawing tools that echo the first vertex at the end get it
 * stripped). Public API: it travels the write requests and, later, the read views; persisted as
 * one JSON(B) column on the aggregate — a record on purpose, never {@code @Embeddable} (the house
 * Hibernate/JSON rule).
 *
 * <p>The COLUMN stays nullable (owner decision: rows from before the refactor keep {@code NULL}
 * until an admin draws them — the database itself was not touched beyond adding the column). The
 * NOT-NULL rule is Java's: {@code City.add} refuses to create a city without one.
 */
public record Polygon(List<Point> ring) {

    public Polygon {
        if (ring == null || ring.isEmpty()) {
            throw new IllegalArgumentException("a polygon needs a ring of vertices");
        }
        List<Point> open = new ArrayList<>(ring);
        if (open.size() > 1 && open.getFirst().equals(open.getLast())) {
            open.removeLast();
        }
        if (open.size() < 3) {
            throw new IllegalArgumentException("a polygon needs at least 3 distinct vertices");
        }
        ring = List.copyOf(open);
    }

    /** An axis-aligned box from two opposite corners — placeholder frames, defaults, tests. */
    public static Polygon box(double latMin, double lngMin, double latMax, double lngMax) {
        return new Polygon(List.of(
                new Point(latMin, lngMin), new Point(latMax, lngMin),
                new Point(latMax, lngMax), new Point(latMin, lngMax)));
    }

    /** Ray-casting point-in-polygon. Points exactly ON the ring may land either side — draw inside, not on. */
    public boolean contains(Point point) {
        boolean inside = false;
        for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++) {
            Point a = ring.get(i);
            Point b = ring.get(j);
            boolean crosses = (a.lat() > point.lat()) != (b.lat() > point.lat())
                    && point.lng() < (b.lng() - a.lng()) * (point.lat() - a.lat()) / (b.lat() - a.lat()) + a.lng();
            if (crosses) {
                inside = !inside;
            }
        }
        return inside;
    }

    /**
     * Whether {@code other} lies inside this polygon, judged by its vertices (an edge slipping out
     * and back across a concave notch between two inside vertices is not caught — a precision this
     * scale does not need).
     */
    public boolean contains(Polygon other) {
        return other.ring().stream().allMatch(this::contains);
    }

    /**
     * Whether the two polygons overlap: a vertex of one inside the other (ray-cast, both directions —
     * catches partial overlap and full containment), or two edges properly crossing (catches a
     * plus-shape overlap where no vertex lands inside). The {@link #contains(Point)} boundary caveat
     * applies: a vertex exactly ON the other's ring may land either side — draw neighbouring outlines
     * with a sliver of space between them, not sharing a border.
     */
    public boolean overlaps(Polygon other) {
        if (other.ring().stream().anyMatch(this::contains) || ring.stream().anyMatch(other::contains)) {
            return true;
        }
        for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++) {
            for (int k = 0, l = other.ring().size() - 1; k < other.ring().size(); l = k++) {
                if (edgesCross(ring.get(j), ring.get(i), other.ring().get(l), other.ring().get(k))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Proper (interior) segment crossing — endpoints merely touching, or collinear runs, do not count. */
    private static boolean edgesCross(Point a, Point b, Point c, Point d) {
        double d1 = orientation(c, d, a);
        double d2 = orientation(c, d, b);
        double d3 = orientation(a, b, c);
        double d4 = orientation(a, b, d);
        return ((d1 > 0 && d2 < 0) || (d1 < 0 && d2 > 0))
                && ((d3 > 0 && d4 < 0) || (d3 < 0 && d4 > 0));
    }

    /** Signed cross product: which side of {@code o→a} the point {@code b} falls on. */
    private static double orientation(Point o, Point a, Point b) {
        return (a.lng() - o.lng()) * (b.lat() - o.lat()) - (a.lat() - o.lat()) * (b.lng() - o.lng());
    }

    /** A WGS-84 vertex. */
    public record Point(double lat, double lng) {

        public Point {
            if (!Double.isFinite(lat) || !Double.isFinite(lng)
                    || lat < -90 || lat > 90 || lng < -180 || lng > 180) {
                throw new IllegalArgumentException("invalid vertex: lat must be in [-90,90], lng in [-180,180]");
            }
        }
    }
}