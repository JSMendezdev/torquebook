package com.torquebook.org;

/** The name broke a validation rule (empty, whitespace-only, or too long). */
public class InvalidNameException extends RuntimeException {
    public InvalidNameException(String message) { super(message); }
}
