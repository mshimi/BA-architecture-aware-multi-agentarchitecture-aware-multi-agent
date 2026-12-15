package com.example.demo.support.internal.domain;

import java.util.UUID;

/**
 * The support module's domain failures — a sealed hierarchy the web layer maps to HTTP: {@link TicketNotFound} → 404,
 * {@link TicketClosed} → 409, the validation ones → 400.
 */
public abstract sealed class SupportException extends RuntimeException
        permits SupportException.TicketNotFound, SupportException.TicketClosed, SupportException.EmptyMessage,
        SupportException.SubjectTooLong, SupportException.MessageTooLong, SupportException.TooManyAttachments,
        SupportException.AttachmentTooLarge, SupportException.AttachmentType, SupportException.NotOwner {

    protected SupportException(String message) {
        super(message);
    }

    /** No ticket for the given id. */
    public static final class TicketNotFound extends SupportException {
        public TicketNotFound(UUID ticketId) {
            super("support ticket " + ticketId + " not found");
        }
    }

    /** A write was attempted on a closed ticket (closure is terminal). */
    public static final class TicketClosed extends SupportException {
        public TicketClosed(UUID ticketId) {
            super("support ticket " + ticketId + " is closed");
        }
    }

    /** A message carried neither a body nor an attachment. */
    public static final class EmptyMessage extends SupportException {
        public EmptyMessage() {
            super("a message needs a body or at least one attachment");
        }
    }

    /** An admin subject exceeded the maximum length. */
    public static final class SubjectTooLong extends SupportException {
        public SubjectTooLong() {
            super("subject exceeds " + Subjects.MAX_ADMIN_SUBJECT + " characters");
        }
    }

    /**
     * A message body beyond the accepted length. The column is {@code text} so the database imposes no practical
     * limit; this is the deliberate application ceiling, so an oversized body is a 400 the client can act on rather
     * than an unbounded row.
     */
    public static final class MessageTooLong extends SupportException {
        public MessageTooLong(int max) {
            super("message body exceeds " + max + " characters");
        }
    }

    /** More than the allowed number of attachments on one message. */
    public static final class TooManyAttachments extends SupportException {
        public TooManyAttachments(int max) {
            super("at most " + max + " attachments per message");
        }
    }

    /** An attachment exceeded the size limit. */
    public static final class AttachmentTooLarge extends SupportException {
        public AttachmentTooLarge(long maxBytes) {
            super("attachment exceeds the " + maxBytes + "-byte limit");
        }
    }

    /** An attachment had an unsupported content type. */
    public static final class AttachmentType extends SupportException {
        public AttachmentType(String mimeType) {
            super("unsupported attachment type: " + mimeType);
        }
    }

    /** A missing / invalid actor (blank user or admin id). */
    public static final class NotOwner extends SupportException {
        public NotOwner() {
            super("missing or invalid actor");
        }
    }
}
