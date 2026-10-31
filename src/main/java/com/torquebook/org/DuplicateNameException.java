package com.torquebook.org;

/** Another item in the same business already has this name (ignoring letter case). */
public class DuplicateNameException extends RuntimeException {
    public DuplicateNameException(String message) { super(message); }
}
