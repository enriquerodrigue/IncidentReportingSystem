package com.incidents.common;

/** Thrown when creating something that must be unique already exists. Mapped to 409 Conflict. */
public class DuplicateResourceException extends RuntimeException {
    public DuplicateResourceException(String message) {
        super(message);
    }
}
