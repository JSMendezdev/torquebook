package com.torquebook.tasks;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * The user id sent with an assignment is unknown, in another business, or a person the caller
 * may not see. All three give the same 404, so nothing is revealed about which it was.
 */
@ResponseStatus(HttpStatus.NOT_FOUND)
public class AssigneeNotFoundException extends RuntimeException {
    public AssigneeNotFoundException() {
        super("Person not found.");
    }
}
