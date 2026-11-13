package com.torquebook.tasks;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** The card does not exist or belongs to another business. Both look the same: 404. */
@ResponseStatus(HttpStatus.NOT_FOUND)
public class TaskCardNotFoundException extends RuntimeException {
    public TaskCardNotFoundException() {
        super("Task card not found.");
    }
}
