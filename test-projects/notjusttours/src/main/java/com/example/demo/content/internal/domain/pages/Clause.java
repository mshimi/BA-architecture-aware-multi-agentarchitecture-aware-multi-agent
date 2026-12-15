package com.example.demo.content.internal.domain.pages;

import com.example.demo.shared.domain.i18n.Translated;

/**
 * One numbered block of a long-form document — a terms clause, a privacy section, a cookie rule, an imprint
 * disclosure. Shared by every legal page rather than redeclared per page: the four documents differ in their words,
 * not in their shape, and a reader navigates all of them the same way.
 *
 * <p>{@code anchor} is the URL fragment ({@code #cancellations}) the table of contents links to and the outside world
 * may already have bookmarked — it is part of the page's contract, so an admin renaming a heading must not silently
 * break it, and it stays language-neutral for the same reason.
 *
 * <p>{@code body} is <strong>restricted markdown</strong>, not HTML: blank-line-separated paragraphs, {@code - }
 * bullets, {@code **bold**}, {@code *italic*}, {@code [label](/href)} links, and a single newline inside a paragraph
 * as a line break. Placeholders in braces — {@code {legalName}}, {@code {privacyEmail}}, {@code {city}} — are filled
 * from the {@code company} page at render time, so the address and registration facts are stated in one place and
 * every document follows. The storefront builds React nodes from this by hand; nothing is ever injected as raw HTML.
 *
 * <p>{@code callout} is the optional highlighted aside for the point readers scan for (a cancellation window, how to
 * exercise a right); null when the clause has none.
 */
public record Clause(boolean visible, String anchor, Translated<String> heading, Translated<String> body,
        Callout callout) {

    /** A clause with no aside. */
    public Clause(boolean visible, String anchor, Translated<String> heading, Translated<String> body) {
        this(visible, anchor, heading, body, null);
    }

    /** The highlighted aside inside a clause — same restricted markdown in its {@code body}. */
    public record Callout(Translated<String> title, Translated<String> body) {
    }
}
