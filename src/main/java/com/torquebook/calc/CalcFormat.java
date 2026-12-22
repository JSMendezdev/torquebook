package com.torquebook.calc;

import java.math.BigDecimal;
import java.math.MathContext;

/** Turns a result into the text shown on the page and saved in the history. */
public final class CalcFormat {

    /** A double holds 15-17 digits; the last few are rounding noise (0.1+0.2 = 0.30000000000000004). */
    private static final MathContext DIGITS = new MathContext(12);

    private static final BigDecimal LARGE = new BigDecimal("1e15");
    private static final BigDecimal SMALL = new BigDecimal("1e-9");

    private CalcFormat() {}

    /**
     * 12 significant digits, no trailing zeros: 14, 0.3, 0.333333333333. Very large and very
     * small numbers use scientific notation: 1e+20, 9.09494701773e-13.
     */
    public static String format(double value) {
        return format(value, DIGITS);
    }

    /** The same with only 4 significant digits, for a caption such as "y shown from -1.1 to 1.1". */
    public static String brief(double value) {
        return format(value, new MathContext(4));
    }

    private static String format(double value, MathContext precision) {
        BigDecimal rounded = new BigDecimal(value).round(precision).stripTrailingZeros();
        if (rounded.signum() == 0) {
            return "0";
        }
        BigDecimal size = rounded.abs();
        if (size.compareTo(LARGE) < 0 && size.compareTo(SMALL) >= 0) {
            return rounded.toPlainString();
        }
        // Scientific: the digits with a point after the first one, then the power of ten.
        String digits = rounded.unscaledValue().abs().toString();
        int exponent = rounded.precision() - rounded.scale() - 1;
        String mantissa = digits.length() == 1 ? digits : digits.charAt(0) + "." + digits.substring(1);
        return (rounded.signum() < 0 ? "-" : "") + mantissa + (exponent < 0 ? "e-" : "e+") + Math.abs(exponent);
    }
}
