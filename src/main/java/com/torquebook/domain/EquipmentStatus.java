package com.torquebook.domain;

/** Equipment is never deleted; RETIRED keeps its record for maintenance history. */
public enum EquipmentStatus {
    ACTIVE("Active"),
    OUT_OF_SERVICE("Out of service"),
    RETIRED("Retired");

    private final String label;

    EquipmentStatus(String label) { this.label = label; }

    public String getLabel() { return label; }
}
