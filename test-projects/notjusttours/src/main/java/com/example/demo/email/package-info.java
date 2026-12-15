/**
 * The {@code email} module: transactional mail to one person, sent in reaction to something that already
 * happened. Verification and password-reset links ({@code iam}), the pickup confirmation
 * ({@code fulfilment}), and the support-ticket alerts ({@code support}).
 *
 * <p><strong>The wording is admin-editable, and ships built in.</strong> Each mail is an
 * {@code EmailTemplateKind} — the enum IS the primary key of {@code email_templates}, so there is one row per
 * mail and no surrogate id. A row exists only once somebody has reworded that mail; until then it renders from
 * {@code EmailTemplateDefaults}, filled for all twelve languages, so a fresh database sends correct email with
 * that table empty. Nothing is seeded: seeded rows would make "the wording we shipped" and "the wording we
 * changed" indistinguishable. Each kind declares the placeholders its copy may use, which is what the editor
 * offers, what a save is validated against, and what the renderer falls back over — saved copy naming an
 * unknown placeholder is discarded in favour of the built-in, because a customer must never receive braces on
 * the mail that activates their account.
 *
 * <p><strong>Almost a pure reactor.</strong> Every send is driven by another module's event through an
 * {@code @ApplicationModuleListener}; nothing here is called synchronously and the module publishes no
 * events of its own. That is what makes mail safe to be slow, to fail, and to be retried by the event
 * registry without holding a transaction open behind it. The one inbound surface is the template editor
 * ({@code /api/admin/email-templates}) — nothing about SENDING is ever called synchronously.
 *
 * <p><strong>Listeners are filed under the module that PUBLISHES the event</strong> — {@code listeners/iam},
 * {@code listeners/fulfilment}, {@code listeners/support} — not by what the mail is about. The question this
 * module gets asked is "who else's change reaches the customer, and where does that arrive?", and the folder
 * answers it: when {@code support} adds an event, there is one obvious place for the mail that reacts to it,
 * and the blast radius of that module's changes is a single directory. The tests mirror it one for one,
 * because the listeners are package-private (a reactor's entry points should be) and a test can only reach
 * them from alongside.
 *
 * <p><strong>Privacy:</strong> events name a person by id, never by address. The address is resolved at send
 * time through {@link com.example.demo.email.external.IamGateway} — a deleted account yields no recipient
 * and the send is skipped rather than delivering to a stale address kept in an event payload.
 *
 * <p><strong>Sender:</strong> {@code EmailSender} is the port. SMTP in the environments that have a mail
 * host; a logging sender everywhere else, so a developer sees the mail that would have gone without one
 * leaving the machine.
 *
 * <p><strong>Configuration</strong> stays under the {@code notification.email.*} keys ({@code from},
 * {@code support-inbox}, {@code verify-path}, {@code reset-path}). They name a channel rather than a Java
 * package, and every environment's {@code .env} already carries them — the module split is not a reason to
 * break a deployment.
 *
 * <p>Split out of the former {@code notification} module (2026-08-05) together with
 * {@code adminnotification} and {@code pushnotification}. The three shared no code — an email template and a
 * push payload have nothing in common — so being one module bought nothing and hid nothing: every class was
 * compile-visible to the other two channels. As separate modules each channel's sub-packages are
 * Modulith-internal, and the boundary between them is enforced rather than merely intended.
 */
package com.example.demo.email;
