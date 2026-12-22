package com.torquebook.calc;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The four workshop torque calculators. Plain Java, like the expression engine: text in, a
 * TorqueResult out, or a CalcException with a message for the user.
 *
 * The arithmetic uses BigDecimal, not double. A double stores 0.1 only approximately; a
 * BigDecimal stores decimal digits exactly, like doing the sum on paper. For a number someone
 * will set on a torque wrench, the rounding must happen once, at the end, where we choose it.
 */
public final class TorqueCalculators {

    /** Shown under every result. The calculator is an aid; it does not replace the spec. */
    public static final String NOTICE = "The manufacturer's specification is always the authority."
            + " Check this result against it before tightening.";

    /** 1 ft·lb in N·m (from 1 lbf = 4.4482216152605 N and 1 ft = 0.3048 m). Rounds to 1.35582. */
    static final BigDecimal NM_PER_FT_LB = new BigDecimal("1.3558179483");

    /** Exact: a foot is 12 inches. */
    static final BigDecimal IN_LB_PER_FT_LB = new BigDecimal("12");

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal TEN = BigDecimal.TEN;

    /** 16 significant digits for the steps in between; far more than the 1 or 2 decimals shown. */
    private static final MathContext STEPS = MathContext.DECIMAL64;

    /** Up to 6 digits, then optionally a point and up to 4 more: 85, 85.5, 0.25, .25 */
    private static final Pattern NUMBER = Pattern.compile("\\d{1,6}(\\.\\d{1,4})?|\\.\\d{1,4}");

    private TorqueCalculators() {}

    // ---- 1. unit conversion ----

    public static TorqueResult convert(String value, String unit) {
        BigDecimal v = positive(value, "Torque");
        TorqueUnit from = choice(TorqueUnit.class, unit, "torque unit");
        String given = plain(v) + " " + from.getLabel();
        String k = NM_PER_FT_LB.toPlainString();
        String first;
        String second;
        List<String> working;
        switch (from) {
            case FOOT_POUND:
                first = show(to(v, from, TorqueUnit.NEWTON_METRE), TorqueUnit.NEWTON_METRE);
                second = show(to(v, from, TorqueUnit.INCH_POUND), TorqueUnit.INCH_POUND);
                working = List.of(given + " × " + k + " = " + first, given + " × 12 = " + second);
                break;
            case NEWTON_METRE:
                first = show(to(v, from, TorqueUnit.FOOT_POUND), TorqueUnit.FOOT_POUND);
                second = show(to(v, from, TorqueUnit.INCH_POUND), TorqueUnit.INCH_POUND);
                working = List.of(given + " ÷ " + k + " = " + first, given + " ÷ " + k + " × 12 = " + second);
                break;
            default: // INCH_POUND
                first = show(to(v, from, TorqueUnit.FOOT_POUND), TorqueUnit.FOOT_POUND);
                second = show(to(v, from, TorqueUnit.NEWTON_METRE), TorqueUnit.NEWTON_METRE);
                working = List.of(given + " ÷ 12 = " + first, given + " ÷ 12 × " + k + " = " + second);
        }
        String answer = first + "; " + second;
        return new TorqueResult("convert", "1 ft·lb = " + k + " N·m and 1 ft·lb = 12 in·lb",
                working, answer, "Convert " + given, answer);
    }

    // ---- 2. extension / crowfoot correction ----

    /** setting = desired torque × L ÷ (L + E), for an extension in line with the wrench. */
    public static TorqueResult extension(String desired, String unit, String wrenchLength,
                                         String extensionLength, String lengthUnit) {
        BigDecimal t = positive(desired, "Desired torque");
        TorqueUnit u = choice(TorqueUnit.class, unit, "torque unit");
        BigDecimal l = positive(wrenchLength, "Wrench length (L)");
        BigDecimal e = positive(extensionLength, "Extension length (E)");
        String len = " " + choice(LengthUnit.class, lengthUnit, "length unit").getLabel();

        BigDecimal setting = t.multiply(l).divide(l.add(e), STEPS);
        String answer = show(setting, u);
        String sum = plain(t) + " " + u.getLabel() + " × " + plain(l) + len
                + " ÷ (" + plain(l) + len + " + " + plain(e) + len + ")";
        return new TorqueResult("extension", "wrench setting = desired torque × L ÷ (L + E)",
                List.of(sum + " = " + answer), answer, "Extension: " + sum, answer);
    }

    // ---- 3. torque multiplier ----

    /** output = input × ratio × efficiency. The efficiency is typed as a percentage. */
    public static TorqueResult multiplier(String input, String unit, String ratio, String efficiencyPercent) {
        BigDecimal t = positive(input, "Input torque");
        TorqueUnit u = choice(TorqueUnit.class, unit, "torque unit");
        BigDecimal r = positive(ratio, "Ratio");
        BigDecimal percent = positive(efficiencyPercent, "Efficiency");
        if (percent.compareTo(HUNDRED) > 0) {
            throw new CalcException("Efficiency must be 100 percent or less.");
        }
        BigDecimal efficiency = percent.divide(HUNDRED); // 90 percent -> 0.9, exact

        String answer = show(t.multiply(r).multiply(efficiency), u);
        String sum = plain(t) + " " + u.getLabel() + " × " + plain(r) + " × " + plain(efficiency);
        return new TorqueResult("multiplier", "output torque = input torque × ratio × efficiency",
                List.of(sum + " = " + answer), answer, "Multiplier: " + sum, answer);
    }

    // ---- 4. torque from force and lever arm ----

    /** torque = force × lever arm length, with the force at a right angle to the arm. */
    public static TorqueResult lever(String force, String forceUnit, String length, String lengthUnit) {
        BigDecimal f = positive(force, "Force");
        ForceUnit fu = choice(ForceUnit.class, forceUnit, "force unit");
        BigDecimal l = positive(length, "Lever arm length");
        LengthUnit lu = choice(LengthUnit.class, lengthUnit, "length unit");

        BigDecimal nm = f.multiply(fu.newtons).multiply(l).multiply(lu.metres);
        String sum = plain(f) + " " + fu.getLabel() + " × " + plain(l) + " " + lu.getLabel();
        String answer = show(nm, TorqueUnit.NEWTON_METRE)
                + "; " + show(to(nm, TorqueUnit.NEWTON_METRE, TorqueUnit.FOOT_POUND), TorqueUnit.FOOT_POUND)
                + "; " + show(to(nm, TorqueUnit.NEWTON_METRE, TorqueUnit.INCH_POUND), TorqueUnit.INCH_POUND);
        return new TorqueResult("lever",
                "torque = force × lever arm length (1 lbf = " + ForceUnit.POUND_FORCE.newtons.toPlainString()
                        + " N, 1 in = 25.4 mm, 1 ft = 304.8 mm)",
                List.of(sum + " = " + answer.replace("; ", " = ")), answer, "Force × lever arm: " + sum, answer);
    }

    // ---- shared pieces ----

    /** Converts a torque. Foot-pounds are the middle step, so ft·lb to in·lb is exactly × 12. */
    static BigDecimal to(BigDecimal value, TorqueUnit from, TorqueUnit to) {
        BigDecimal footPounds;
        switch (from) {
            case NEWTON_METRE: footPounds = value.divide(NM_PER_FT_LB, STEPS); break;
            case INCH_POUND: footPounds = value.divide(IN_LB_PER_FT_LB, STEPS); break;
            default: footPounds = value;
        }
        switch (to) {
            case NEWTON_METRE: return footPounds.multiply(NM_PER_FT_LB);
            case INCH_POUND: return footPounds.multiply(IN_LB_PER_FT_LB);
            default: return footPounds;
        }
    }

    /**
     * Rounds for display, once, at the very end: one decimal place from 10 upward (85.7), two
     * below 10 (8.57), halves rounded up. A result that would show as zero is an error, because
     * "0.00" would look like an answer.
     */
    static String show(BigDecimal value, TorqueUnit unit) {
        BigDecimal rounded = value.setScale(2, RoundingMode.HALF_UP);
        if (rounded.compareTo(TEN) >= 0) {
            rounded = value.setScale(1, RoundingMode.HALF_UP);
        }
        if (rounded.signum() == 0) {
            throw new CalcException("Error: Result is smaller than 0.01 " + unit.getLabel());
        }
        return rounded.toPlainString() + " " + unit.getLabel();
    }

    /** A typed number as written back in the working: 85.50 becomes 85.5, .25 becomes 0.25. */
    private static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    /**
     * Reads one number field. Only plain digits with an optional decimal point are accepted;
     * anything else ("85,5", "1e3", "abc", "-5") gets a message instead of a guess.
     */
    static BigDecimal positive(String raw, String label) {
        String text = Calculator.clean(raw);
        if (text.isEmpty()) {
            throw new CalcException(label + " is required.");
        }
        if (!NUMBER.matcher(text).matches()) {
            throw new CalcException(label + " must be a number greater than 0, such as 85 or 85.5"
                    + " (at most 6 digits before the decimal point and 4 after).");
        }
        BigDecimal value = new BigDecimal(text);
        if (value.signum() == 0) {
            throw new CalcException(label + " must be greater than 0.");
        }
        return value;
    }

    /** Reads a dropdown value by its enum name; anything else is refused. */
    static <E extends Enum<E>> E choice(Class<E> type, String raw, String label) {
        for (E option : type.getEnumConstants()) {
            if (option.name().equals(raw)) {
                return option;
            }
        }
        throw new CalcException("Choose a " + label + ".");
    }
}
