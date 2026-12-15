package com.example.demo.geography;

import java.util.UUID;

/**
 * All admin list search / filter / paging criteria for the {@code geography} module, grouped as one
 * nested record per aggregate. Each carries the common knobs — a case-insensitive {@code query}
 * (matched against slug and any name translation; {@code null}/blank ⇒ no text filter), an optional
 * {@code active} tri-state ({@code null} ⇒ both), a nested {@code Sort} field, a {@code desc} direction,
 * and {@code page}/{@code size} (page clamped to ≥0, size to 1..100 by the reader) — plus that
 * aggregate's own filters. Parent filters accept an id <em>or</em> a slug (id wins; an unknown slug
 * yields an empty page).
 */
public interface GeographySearch {

    /** @param query/active/sort/desc/page/size the common knobs; {@code query} also matches the ISO code. */
    record Country(String query, Boolean active, Sort sort, boolean desc, int page, int size) {

        /** Sortable fields for the country list. */
        public enum Sort {
            SLUG,
            ISO_CODE
        }
    }

    /** @param countryId/countrySlug restrict to one country (id wins). */
    record City(String query, Boolean active, UUID countryId, String countrySlug,
                Sort sort, boolean desc, int page, int size) {

        /** Sortable fields for the city list. */
        public enum Sort {
            SLUG,
            SORT_ORDER
        }
    }

    /** @param cityId/citySlug restrict to one city (id wins). */
    record Area(String query, Boolean active, UUID cityId, String citySlug,
                Sort sort, boolean desc, int page, int size) {

        /** Sortable fields for the area list. */
        public enum Sort {
            SLUG,
            SORT_ORDER
        }
    }

    /**
     * @param areaId/areaSlug restrict to area(s) (id wins; area slugs are unique only within a city, so a
     *                        slug keeps locations under <em>any</em> area with it)
     * @param type            restrict to one {@link LocationType}; {@code null} ⇒ all
     */
    record Location(String query, Boolean active, UUID areaId, String areaSlug, LocationType type,
                    Sort sort, boolean desc, int page, int size) {

        /** Sortable fields for the location list. */
        public enum Sort {
            SLUG,
            TYPE
        }
    }

    /**
     * @param countryId/countrySlug restrict to one country (id wins)
     * @param sea                    restrict to one {@link Sea}; {@code null} ⇒ all
     * @param activity               keep only sites offering this {@link Activity}; {@code null} ⇒ all
     */
    record Site(String query, Boolean active, UUID countryId, String countrySlug, Sea sea,
                Activity activity, Sort sort, boolean desc, int page, int size) {

        /** Sortable fields for the site list. */
        public enum Sort {
            SLUG,
            SEA
        }
    }
}