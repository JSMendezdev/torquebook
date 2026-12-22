package com.torquebook.calc;

import java.math.BigDecimal;

/** A length unit and how many metres one of it is (exact by definition: 1 in = 25.4 mm). */
public enum LengthUnit {
    MILLIMETRE("mm", "0.001"), METRE("m", "1"), INCH("in", "0.0254"), FOOT("ft", "0.3048");

    private final String label;
    final BigDecimal metres;

    LengthUnit(String label, String metres) {
        this.label = label;
        this.metres = new BigDecimal(metres);
    }

    public String getLabel() { return label; }
}
