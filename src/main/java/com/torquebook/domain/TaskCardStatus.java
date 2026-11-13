package com.torquebook.domain;

/** Task cards are retired, never deleted. (No retire action exists in the MVP.) */
public enum TaskCardStatus {
    ACTIVE("Active"),
    RETIRED("Retired");

    private final String label;

    TaskCardStatus(String label) { this.label = label; }

    public String getLabel() { return label; }
}
