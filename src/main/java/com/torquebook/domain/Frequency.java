package com.torquebook.domain;

/**
 * How often a task card is meant to be done. Informational only in the MVP: due dates are
 * entered by hand and nothing is scheduled automatically from this (recurrence is Post-MVP).
 */
public enum Frequency {
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    QUARTERLY("Quarterly"),
    SEMIANNUAL("Every 6 months"),
    ANNUAL("Yearly");

    private final String label;

    Frequency(String label) { this.label = label; }

    public String getLabel() { return label; }
}
