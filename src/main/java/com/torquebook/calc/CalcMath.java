package com.torquebook.calc;

/**
 * The math of each operation, with its error rules. Every method either returns a normal
 * (finite) number or throws CalcException; none returns infinity, NaN or an error text.
 */
public final class CalcMath {

    /** 170! is the largest factorial a double can hold (171! is above 1.8e308). */
    static final int MAX_FACTORIAL = 170;

    /** sin/cos results closer to zero than this are rounding noise: sin(Pi) is 1.2e-16, not 0. */
    private static final double TRIG_NOISE = 1e-15;

    static final String TOO_LARGE = "Error: Result too large";
    static final String NOT_REAL = "Error: Result is not a real number";

    private CalcMath() {}

    public static double add(double a, double b) { return finite(a + b); }

    public static double subtract(double a, double b) { return finite(a - b); }

    public static double multiply(double a, double b) { return finite(a * b); }

    public static double divide(double a, double b) {
        if (b == 0) {
            throw new CalcException("Error: division by zero.");
        }
        return finite(a / b);
    }

    public static double power(double base, double exponent) {
        if (base == 0 && exponent <= 0) {
            throw new CalcException("Undefined result for 0 raised to a non-positive power");
        }
        if (base < 0 && exponent != Math.rint(exponent)) {
            // e.g. (-8)^0.5: the answer is a complex number; Math.pow would give NaN
            throw new CalcException(NOT_REAL);
        }
        return finite(Math.pow(base, exponent));
    }

    public static double factorial(double n) {
        if (n < 0 || n != Math.rint(n)) {
            throw new CalcException("Domain Error");
        }
        if (n > MAX_FACTORIAL) {       // also the loop limit: at most 170 turns, never a freeze
            throw new CalcException("Value too large");
        }
        double result = 1;
        for (int i = 2; i <= (int) n; i++) {
            result *= i;
        }
        return result;
    }

    /** The Lanczos numbers for gammaFactorial (the usual set, g = 7, good to about 15 digits). */
    private static final double[] LANCZOS = {
            0.99999999999980993, 676.5203681218851, -1259.1392167224028, 771.32342877765313,
            -176.61502916214059, 12.507343278686905, -0.13857109526572012,
            9.9843695780195716e-6, 1.5056327351493116e-7};

    /**
     * Factorial for a graph. A curve needs a value BETWEEN the whole numbers too, and the gamma
     * function gives one: gamma(n + 1) equals n! at every whole number and joins them smoothly
     * (so 0.5 "factorial" is about 0.886). Whole numbers still use the exact loop above.
     * It has no value at -1, -2, -3...; there the graph gets a gap.
     */
    public static double gammaFactorial(double n) {
        if (n >= 0 && n == Math.rint(n)) {
            return factorial(n);
        }
        if (n > MAX_FACTORIAL) {
            throw new CalcException("Value too large");
        }
        if (n < 0 && n == Math.rint(n)) {
            throw new CalcException("Domain Error");
        }
        return finite(gamma(n + 1));
    }

    /** The Lanczos approximation of the gamma function. */
    private static double gamma(double z) {
        if (z < 0.5) {
            // Reflection: the formula below works for z >= 0.5; this rule gives the rest.
            return Math.PI / (Math.sin(Math.PI * z) * gamma(1 - z));
        }
        z -= 1;
        double sum = LANCZOS[0];
        for (int i = 1; i < LANCZOS.length; i++) {
            sum += LANCZOS[i] / (z + i);
        }
        double t = z + 7.5;
        return Math.sqrt(2 * Math.PI) * Math.pow(t, z + 0.5) * Math.exp(-t) * sum;
    }

    public static double ln(double value) {
        if (value <= 0) {
            throw new CalcException("Error: ln expects positive value");
        }
        return Math.log(value);
    }

    public static double sin(double angle, AngleMode mode) {
        return dropNoise(Math.sin(radians(angle, mode)));
    }

    public static double cos(double angle, AngleMode mode) {
        return dropNoise(Math.cos(radians(angle, mode)));
    }

    public static double tan(double angle, AngleMode mode) {
        double radians = radians(angle, mode);
        if (dropNoise(Math.cos(radians)) == 0) {
            // tan = sin / cos, so at 90 degrees it has no value. Math.tan would return a
            // huge wrong number (1.6e16) instead.
            throw new CalcException("Error: tan is undefined for this angle");
        }
        return dropNoise(Math.tan(radians));
    }

    private static double radians(double angle, AngleMode mode) {
        return mode == AngleMode.DEGREES ? Math.toRadians(angle) : angle;
    }

    private static double dropNoise(double value) {
        return Math.abs(value) < TRIG_NOISE ? 0 : value;
    }

    /** The last line of defence: a result of infinity or NaN is an error, never an answer. */
    static double finite(double value) {
        if (Double.isNaN(value)) {
            throw new CalcException(NOT_REAL);
        }
        if (Double.isInfinite(value)) {
            throw new CalcException(TOO_LARGE);
        }
        return value;
    }
}
