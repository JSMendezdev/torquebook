package com.torquebook.calc;

/** The three torque units of the workshop calculators, with the label shown on the page. */
public enum TorqueUnit {
    NEWTON_METRE("N·m"), FOOT_POUND("ft·lb"), INCH_POUND("in·lb");

    private final String label;

    TorqueUnit(String label) { this.label = label; }

    public String getLabel() { return label; }
}
