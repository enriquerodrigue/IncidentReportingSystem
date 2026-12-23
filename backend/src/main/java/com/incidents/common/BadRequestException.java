package com.incidents.common;

/** The request is well-formed but its values don't make sense (e.g. a location that doesn't exist). Mapped to 400. */
public class BadRequestException extends RuntimeException {
    private final String field;

    public BadRequestException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
