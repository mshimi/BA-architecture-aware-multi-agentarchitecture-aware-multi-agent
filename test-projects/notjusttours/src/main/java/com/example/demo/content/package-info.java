/**
 * Content — editable storefront page content (the CMS). Each page (keyed, e.g. {@code home}) is an ordered list of
 * typed, polymorphic <strong>sections</strong> — a {@code Hero}, a {@code Services} block, a {@code HowItWorks} — each
 * a record carrying its own translated copy and image references, persisted as a single {@code jsonb} document. Every
 * section is tagged with a {@code type} discriminator (so the right record is restored on read) and a stable
 * {@code key} (its handle within the page), and can be hidden without deleting it.
 *
 * <p>A page's shape is <strong>owned by the backend</strong>: each page ships built-in defaults, filled for every
 * storefront language, so it renders before an admin has saved anything. A saved page overrides its defaults; the whole
 * page is edited and replaced as a unit (with {@code @Version} optimistic locking). Only registered pages can be saved.
 * The frontend read serves the page's <strong>visible</strong> sections ({@code GET /api/frontend/pages/{key}} — not
 * public: the storefront SSR reaches it with the shared frontend key, falling back to defaults); admin read/write sees
 * every section ({@code /api/admin/pages/**}, ROLE_ADMIN).
 *
 * <p>The module also owns <strong>FAQs</strong> — reusable translated Q&amp;As, grouped by category, which a page's FAQ
 * section references by id. They are served (active ones only) at {@code /api/frontend/faqs} and are versioned
 * together with page content, below.
 *
 * <p>Outbound, this module <em>implements</em> one foreign SPI: {@code shared}'s
 * {@link com.example.demo.shared.web.ResourceVersionSource} (see {@code internal/infrastructure}), which reports the
 * current fingerprint of everything the CMS serves as {@code X-Content-Version} on every API response so clients can
 * cache content and revalidate cheaply. It is declared over there, not here, because content depends heavily on
 * shared and the reverse import would close a module cycle.
 */
package com.example.demo.content;
