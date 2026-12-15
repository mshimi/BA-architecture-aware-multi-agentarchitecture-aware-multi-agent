package com.example.demo.support.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The rune-aware subject / excerpt derivation. */
class SubjectsTest {

    @Test
    void blankBodyGivesADefaultSubject() {
        assertThat(Subjects.subject("   ")).isEqualTo("New conversation");
        assertThat(Subjects.subject(null)).isEqualTo("New conversation");
    }

    @Test
    void aShortBodyIsTheWholeSubjectTrimmed() {
        assertThat(Subjects.subject("  My booking was cancelled  ")).isEqualTo("My booking was cancelled");
    }

    @Test
    void aLongBodyIsCutAtAWordBoundaryWithAnEllipsis() {
        String body = "The quick brown fox jumps over the lazy dog and then keeps on running far into the night";
        String subject = Subjects.subject(body);

        assertThat(subject).endsWith("…");
        assertThat(subject.codePointCount(0, subject.length())).isLessThanOrEqualTo(61); // ≤60 + the ellipsis
        assertThat(subject).startsWith("The quick brown fox");
        assertThat(subject).doesNotEndWith(" …"); // trailing whitespace stripped before the ellipsis
    }

    @Test
    void aShortExcerptIsTheWholeBody() {
        assertThat(Subjects.excerpt("  hello there  ")).isEqualTo("hello there");
    }

    @Test
    void aLongExcerptIsCappedWithAnEllipsis() {
        String body = "x".repeat(200);
        String excerpt = Subjects.excerpt(body);

        assertThat(excerpt).endsWith("…");
        assertThat(excerpt.codePointCount(0, excerpt.length())).isEqualTo(121); // 120 + the ellipsis
    }
}
