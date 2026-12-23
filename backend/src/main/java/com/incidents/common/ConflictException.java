package com.incidents.common;

/** The action isn't allowed in the record's current state (e.g. admin review before supervisor review). Mapped to 409. */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
