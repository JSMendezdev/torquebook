package com.torquebook.accounts;

import java.util.List;

/** An import was refused. Nothing was created; errors says what to fix, line by line. */
public class UserImportException extends RuntimeException {

    private final List<String> errors;

    public UserImportException(List<String> errors) {
        super(errors.isEmpty() ? "The import was refused." : errors.get(0));
        this.errors = List.copyOf(errors);
    }

    public List<String> getErrors() { return errors; }
}
