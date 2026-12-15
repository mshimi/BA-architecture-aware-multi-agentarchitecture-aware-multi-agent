package com.example.demo.content.internal.domain.pages;

/**
 * Thrown when a save would put a structurally invalid section list on a page — a section with no {@link Section#key()
 * key}, two sections sharing one, or a section type that does not belong on that page. The page is stored as one JSON
 * document with no schema behind it, so these are the invariants nothing else can catch: a blank or duplicated key
 * breaks the image editor (which finds a section <em>by</em> key) and the admin's per-section addressing, and a foreign
 * type would sit in the document forever, rendered by nothing. Mapped to {@code 400 Bad Request} at the web edge.
 */
public class InvalidPageSectionsException extends RuntimeException {

    public InvalidPageSectionsException(String message) {
        super(message);
    }
}
