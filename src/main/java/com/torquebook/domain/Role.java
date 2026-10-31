package com.torquebook.domain;

/** The four generic roles. The label is what the user sees on screen. */
public enum Role {
    ADMINISTRATOR("Administrator"),
    DEPARTMENT_MANAGER("Department Manager"),
    WORK_CENTER_SUPERVISOR("Work Center Supervisor"),
    TECHNICIAN("Technician");

    private final String label;

    Role(String label) { this.label = label; }

    public String getLabel() { return label; }
}
