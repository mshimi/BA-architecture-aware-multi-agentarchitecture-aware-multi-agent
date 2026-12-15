package com.example.demo.shared.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The digest has to depend on <em>what</em> a payload contains and never on the order a map happened to hand its
 * entries over in. That is the whole reason this class exists rather than a plain {@code writeValueAsString}: the
 * JDK's immutable maps salt their iteration order per process, so an order-sensitive digest would change on every
 * restart and tell every client to refetch after each deploy.
 */
class CanonicalDigestTest {

    @Test
    void objectKeyOrderDoesNotChangeTheDigest() {
        Map<String, String> oneWay = new LinkedHashMap<>();
        oneWay.put("alpha", "1");
        oneWay.put("beta", "2");
        oneWay.put("gamma", "3");

        Map<String, String> theOther = new LinkedHashMap<>();
        theOther.put("gamma", "3");
        theOther.put("alpha", "1");
        theOther.put("beta", "2");

        assertThat(CanonicalDigest.of(oneWay)).isEqualTo(CanonicalDigest.of(theOther));
    }

    @Test
    void keyOrderIsNormalizedAtEveryNestingLevel() {
        Map<String, Object> outerFirst = new LinkedHashMap<>();
        outerFirst.put("page", new LinkedHashMap<>(Map.of()));
        Map<String, String> innerFirst = new LinkedHashMap<>();
        innerFirst.put("title", "a");
        innerFirst.put("body", "b");
        outerFirst.put("section", innerFirst);

        Map<String, Object> outerSecond = new LinkedHashMap<>();
        Map<String, String> innerSecond = new LinkedHashMap<>();
        innerSecond.put("body", "b");
        innerSecond.put("title", "a");
        outerSecond.put("section", innerSecond);
        outerSecond.put("page", new LinkedHashMap<>(Map.of()));

        assertThat(CanonicalDigest.of(outerFirst)).isEqualTo(CanonicalDigest.of(outerSecond));
    }

    @Test
    void translatedValuesDigestTheSameWhateverOrderTheyWereBuiltIn() {
        Map<Language, String> oneWay = new LinkedHashMap<>();
        oneWay.put(Language.ENGLISH, "Hello");
        oneWay.put(Language.GERMAN, "Hallo");

        Map<Language, String> theOther = new LinkedHashMap<>();
        theOther.put(Language.GERMAN, "Hallo");
        theOther.put(Language.ENGLISH, "Hello");

        assertThat(CanonicalDigest.of(new Translated<>(oneWay)))
                .isEqualTo(CanonicalDigest.of(new Translated<>(theOther)));
    }

    @Test
    void aChangedValueChangesTheDigest() {
        assertThat(CanonicalDigest.of(Map.of("headline", "Discover Egypt")))
                .isNotEqualTo(CanonicalDigest.of(Map.of("headline", "Discover Cairo")));
    }

    @Test
    void aChangedKeyChangesTheDigest() {
        assertThat(CanonicalDigest.of(Map.of("headline", "Discover Egypt")))
                .isNotEqualTo(CanonicalDigest.of(Map.of("heading", "Discover Egypt")));
    }

    /** Arrays must stay order-sensitive: for page sections and the language list, the order <em>is</em> the content. */
    @Test
    void arrayOrderIsPartOfTheDigest() {
        assertThat(CanonicalDigest.of(List.of("hero", "services")))
                .isNotEqualTo(CanonicalDigest.of(List.of("services", "hero")));
    }

    @Test
    void theSamePayloadTwiceGivesTheSameDigest() {
        List<Map<String, String>> payload = List.of(Map.of("a", "1"), Map.of("b", "2"));

        assertThat(CanonicalDigest.of(payload)).isEqualTo(CanonicalDigest.of(payload));
    }

    @Test
    void isShortLowercaseHex() {
        assertThat(CanonicalDigest.of(Map.of("a", "1"))).matches("[0-9a-f]{16}");
    }
}
