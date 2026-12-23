package com.incidents.common;

/** Thrown when a requested record doesn't exist. Mapped to 404 Not Found. */
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
