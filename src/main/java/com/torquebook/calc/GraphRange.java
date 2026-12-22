package com.torquebook.calc;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.regex.Pattern;

/**
 * The part of the x axis a graph shows, and the neighbouring ranges for the zoom and move
 * links. BigDecimal, so the numbers in the links stay short and readable (-5, 2.5), without
 * the rounding noise of a double. They are kept to 6 decimals, the same as the boxes accept.
 */
public record GraphRange(BigDecimal min, BigDecimal max) {

    public static final GraphRange DEFAULT = new GraphRange(new BigDecimal("-10"), BigDecimal.TEN);

    /** x may be from -999999 to 999999, with up to 6 decimals. A plain minus sign is fine here. */
    private static final Pattern NUMBER = Pattern.compile("-?(\\d{1,6}(\\.\\d{1,6})?|\\.\\d{1,6})");
    private static final BigDecimal LIMIT = new BigDecimal("999999");
    private static final BigDecimal NARROWEST = new BigDecimal("0.0001");
    private static final BigDecimal TWO = new BigDecimal("2");

    /** Reads the two boxes. An empty box means the usual value (-10 or 10). */
    public static GraphRange of(String rawMin, String rawMax) {
        BigDecimal min = bound(rawMin, "x from", DEFAULT.min);
        BigDecimal max = bound(rawMax, "x to", DEFAULT.max);
        if (min.compareTo(max) >= 0) {
            throw new CalcException("\"x from\" must be less than \"x to\".");
        }
        if (max.subtract(min).compareTo(NARROWEST) < 0) {
            throw new CalcException("The x range must be at least " + NARROWEST.toPlainString() + " wide.");
        }
        return new GraphRange(min, max);
    }

    private static BigDecimal bound(String raw, String label, BigDecimal usual) {
        String text = Calculator.clean(raw);
        if (text.isEmpty()) {
            return usual;
        }
        if (!NUMBER.matcher(text).matches()) {
            throw new CalcException("\"" + label + "\" must be a number between -999999 and 999999,"
                    + " such as -10 or 2.5 (at most 6 decimals).");
        }
        return new BigDecimal(text);
    }

    public String minText() { return min.stripTrailingZeros().toPlainString(); }

    public String maxText() { return max.stripTrailingZeros().toPlainString(); }

    /** Half as wide, same center. Null when that would be too narrow (the link is then not shown). */
    public GraphRange zoomIn() {
        return around(center(), halfWidth().divide(TWO));
    }

    /** Twice as wide, same center. Null when that would pass the limit. */
    public GraphRange zoomOut() {
        return around(center(), halfWidth().multiply(TWO));
    }

    /** The same width, moved half a picture to the left. */
    public GraphRange left() {
        return around(center().subtract(halfWidth()), halfWidth());
    }

    public GraphRange right() {
        return around(center().add(halfWidth()), halfWidth());
    }

    private BigDecimal center() { return min.add(max).divide(TWO); }

    private BigDecimal halfWidth() { return max.subtract(min).divide(TWO); }

    private static GraphRange around(BigDecimal center, BigDecimal halfWidth) {
        BigDecimal min = center.subtract(halfWidth).setScale(6, RoundingMode.HALF_UP);
        BigDecimal max = center.add(halfWidth).setScale(6, RoundingMode.HALF_UP);
        boolean ok = max.subtract(min).compareTo(NARROWEST) >= 0
                && min.abs().compareTo(LIMIT) <= 0 && max.abs().compareTo(LIMIT) <= 0;
        return ok ? new GraphRange(min, max) : null;
    }
}
