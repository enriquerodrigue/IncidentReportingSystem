package com.incidents.common;

/** Reset link is unknown, already used, expired, or for a disabled account. Mapped to 400. */
public class InvalidResetTokenException extends RuntimeException {
    public InvalidResetTokenException() {
        super("This reset link is invalid or has expired. Please request a new one.");
    }
}
