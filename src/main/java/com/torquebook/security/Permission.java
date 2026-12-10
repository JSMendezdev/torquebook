package com.torquebook.security;

/** One thing a user might be allowed to do. Mirrors the rows of the approved permission table. */
public enum Permission {
    VIEW_ORG_WIDE("View maintenance org-wide"),
    VIEW_DEPARTMENT("View maintenance in own department"),
    VIEW_WORK_CENTER("View maintenance in own work center"),
    VIEW_ASSIGNED("View assigned maintenance"),
    RECORD_COMPLETION("Record completed maintenance"),
    SCHEDULE_MAINTENANCE("Schedule maintenance (approved Nov 12, 2026)"),
    ASSIGN_MAINTENANCE("Assign maintenance"),
    CREATE_DEPARTMENT("Create a department"),
    CREATE_WORK_CENTER("Create a work center (Administrator only; added in step 3)"),
    VIEW_EQUIPMENT("View equipment (within own scope)"),
    REGISTER_EQUIPMENT("Register equipment"),
    EDIT_EQUIPMENT("Edit equipment"),
    RETIRE_EQUIPMENT("Retire equipment"),
    MANAGE_TASK_CARDS("Create or revise a task card"),
    TRIGGER_INSPECTION("Trigger a quality inspection (post-MVP)"),
    RECORD_SPOT_CHECK("Record a spot check (post-MVP)"),
    MANAGE_USERS("Manage user accounts and roles"),
    VIEW_AUDIT_LOG("View the audit log (Administrator only; added in step 14)");

    private final String label;

    Permission(String label) { this.label = label; }

    public String getLabel() { return label; }
}
