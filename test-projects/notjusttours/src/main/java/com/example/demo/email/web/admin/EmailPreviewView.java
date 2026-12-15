package com.example.demo.email.web.admin;

/**
 * A rendered draft — what the admin's current copy produces, before it is saved.
 *
 * <p>Both parts, because both are sent: {@code html} is what most people will see, {@code text} is what a
 * screen reader, a watch and a spam filter read. An editor that previewed only the pretty one would let the
 * plain part rot unnoticed.
 */
record EmailPreviewView(String subject, String text, String html) {
}
