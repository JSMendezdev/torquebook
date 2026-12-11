package com.torquebook.domain;

/** What kind of thing an audit log entry describes. Stored by name; the label is what the page shows. */
public enum AuditAction {
    LOGIN("Logged in"),
    LOGIN_FAILED("Failed login"),
    ACCESS_DENIED("Permission denied"),
    PASSWORD_CHANGED("Changed own password"),
    USER_CREATED("User created"),
    USER_CHANGED("User changed"),
    USER_DISABLED("User disabled"),
    USER_ENABLED("User enabled"),
    PASSWORD_RESET("Password reset"),
    DEPARTMENT_CREATED("Department created"),
    WORK_CENTER_CREATED("Work center created"),
    DEPARTMENT_RENAMED("Department renamed"),
    WORK_CENTER_RENAMED("Work center renamed"),
    EQUIPMENT_REGISTERED("Equipment registered"),
    EQUIPMENT_EDITED("Equipment edited"),
    EQUIPMENT_RETIRED("Equipment retired"),
    TASK_SCHEDULED("Task scheduled"),
    TASK_CANCELLED("Task cancelled"),
    TASK_RESCHEDULED("Task due date changed"),
    TASK_ASSIGNED("Task assigned"),
    TASK_UNASSIGNED("Task unassigned"),
    TASK_COMPLETED("Task completed"),
    TASK_CARD_CREATED("Task card created"),
    TASK_CARD_REVISED("Task card revised"),
    TASK_CARD_RETIRED("Task card retired"),
    TASK_CARD_REACTIVATED("Task card reactivated");

    private final String label;

    AuditAction(String label) { this.label = label; }

    public String getLabel() { return label; }
}
