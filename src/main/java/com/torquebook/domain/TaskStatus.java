package com.torquebook.domain;

/** "Overdue" is not a stored status: it means OPEN with a due date before today. */
public enum TaskStatus {
    OPEN("Open"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled");

    private final String label;

    TaskStatus(String label) { this.label = label; }

    public String getLabel() { return label; }
}
