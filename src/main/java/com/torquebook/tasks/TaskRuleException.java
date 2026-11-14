package com.torquebook.tasks;

/** A scheduling or cancelling rule was broken; the message is shown to the user. */
public class TaskRuleException extends RuntimeException {
    public TaskRuleException(String message) { super(message); }
}
