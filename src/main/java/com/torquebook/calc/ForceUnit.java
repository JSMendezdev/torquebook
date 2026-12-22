package com.torquebook.calc;

import java.math.BigDecimal;

/** A force unit and how many newtons one of it is. */
public enum ForceUnit {
    NEWTON("N", "1"), POUND_FORCE("lbf", "4.4482216153");

    private final String label;
    final BigDecimal newtons;

    ForceUnit(String label, String newtons) {
        this.label = label;
        this.newtons = new BigDecimal(newtons);
    }

    public String getLabel() { return label; }
}
