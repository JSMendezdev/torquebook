package com.torquebook.calc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The expression calculator: parsing, order of operations, every operation and every error. */
class CalculatorTests {

    private static double rad(String text) {
        return Calculator.evaluate(text, AngleMode.RADIANS);
    }

    private static double deg(String text) {
        return Calculator.evaluate(text, AngleMode.DEGREES);
    }

    private static void assertError(String text, String message) {
        assertThatThrownBy(() -> rad(text)).as(text)
                .isInstanceOf(CalcException.class).hasMessage(message);
    }

    // ---- parsing and order of operations ----

    @ParameterizedTest
    @CsvSource(delimiter = '=', value = {
            "2+3*4 = 14",
            "(2+3)*4 = 20",
            "7-2*3 = 1",
            "2-3-4 = -5",        // left to right
            "8/2/2 = 2",         // left to right
            "2^10 = 1024",
            "2^3^2 = 512",       // right-associative
            "(2^3)^2 = 64",
            "2*3^2 = 18",
            "0^(0+1) = 0",
            "3.5+.5 = 4",
            "3.+1 = 4",
            " 2 +  3 * 4  = 14", // spaces ignored
            "((2)) = 2",
            "!5 = 120",
            "!0 = 1",
            "!3^2 = 36",         // unary binds tighter than ^
            "!!3 = 720",
            "(-)5+2 = -3",
            "(-)2^2 = 4",        // unary binds tighter than ^
            "2^(-)1 = 0.5",
            "(-)(-)3 = 3",
            "(-)!3 = -6",
            "2*(-)3 = -6",
            "cos(0) = 1",
            "cos 0 = 1",
            "sin(0)+1 = 1",
            "ln(e) = 1",
            "ln(e^2) = 2",
            "ln e ^ 2 = 1",      // (ln e)^2
            "2*Pi/Pi = 2",
            "((-)8)^2 = 64",
            "((-)8)^(-)1 = -0.125",
            "1/4 = 0.25",
    })
    void evaluates(String text, double expected) {
        assertThat(rad(text)).as(text).isCloseTo(expected, within(1e-12));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '=', value = {
            "SIN(0) = 0", "Sin(0) = 0", "COS(0) = 1", "TAN(0) = 0", "LN(E) = 1", "ln(E) = 1",
            "PI/pi = 1", "cos(PI) = -1",
    })
    void acceptsAnyCapitalization(String text, double expected) {
        assertThat(rad(text)).as(text).isCloseTo(expected, within(1e-12));
    }

    @Test
    void constantsHaveTheirValues() {
        assertThat(rad("Pi")).isEqualTo(Math.PI);
        assertThat(rad("e")).isEqualTo(Math.E);
    }

    // ---- trig mode ----

    @Test
    void radiansMode() {
        assertThat(rad("sin(Pi/2)")).isCloseTo(1, within(1e-12));
        assertThat(rad("sin(Pi)")).isZero();   // not 1.2e-16
        assertThat(rad("cos(Pi/2)")).isZero();
        assertThat(rad("tan(Pi/4)")).isCloseTo(1, within(1e-12));
        assertThat(rad("tan(Pi)")).isZero();
    }

    @Test
    void degreesMode() {
        assertThat(deg("sin(30)")).isCloseTo(0.5, within(1e-12));
        assertThat(deg("sin(90)")).isCloseTo(1, within(1e-12));
        assertThat(deg("sin(180)")).isZero();
        assertThat(deg("cos(90)")).isZero();
        assertThat(deg("cos(60)")).isCloseTo(0.5, within(1e-12));
        assertThat(deg("tan(45)")).isCloseTo(1, within(1e-12));
    }

    @Test
    void theSameInputDiffersByMode() {
        assertThat(rad("sin(90)")).isCloseTo(0.8939966636, within(1e-9));
        assertThat(deg("sin(90)")).isCloseTo(1, within(1e-12));
    }

    @Test
    void tanIsUndefinedWhereCosIsZero() {
        assertThatThrownBy(() -> deg("tan(90)")).isInstanceOf(CalcException.class)
                .hasMessage("Error: tan is undefined for this angle");
        assertThatThrownBy(() -> deg("tan(270)")).isInstanceOf(CalcException.class);
        assertThatThrownBy(() -> rad("tan(Pi/2)")).isInstanceOf(CalcException.class);
    }

    // ---- power ----

    @ParameterizedTest
    @ValueSource(strings = {"0^0", "0^(-)1", "0^0+1", "0^(-)0.5", "(1-1)^0"})
    void zeroToANonPositivePowerIsUndefined(String text) {
        assertError(text, "Undefined result for 0 raised to a non-positive power");
    }

    @ParameterizedTest
    @ValueSource(strings = {"10^400", "10^300*10^300", "10^308+10^308+10^308*10", "(-)10^300*10^300",
            "2^2000", "!170*!170"})
    void aResultTooLargeIsAnErrorNotInfinity(String text) {
        assertError(text, "Error: Result too large");
    }

    @ParameterizedTest
    @ValueSource(strings = {"((-)8)^0.5", "(-)8^0.5", "((-)8)^(1/3)", "((-)1)^(-)0.5"})
    void aNegativeNumberToAFractionalPowerIsNotReal(String text) {
        assertError(text, "Error: Result is not a real number");
    }

    @Test
    void zeroToAPositivePowerIsZero() {
        assertThat(rad("0^5")).isZero();
        assertThat(rad("0^0.5")).isZero();
    }

    // ---- factorial ----

    @ParameterizedTest
    @ValueSource(strings = {"!2.5", "!(-)1", "!0.5", "!(-)3", "!Pi"})
    void factorialNeedsAWholeNumberFromZero(String text) {
        assertError(text, "Domain Error");
    }

    @ParameterizedTest
    @ValueSource(strings = {"!171", "!1000", "!999999999999", "!(10^300)"})
    void aHugeFactorialStopsAtOnce(String text) {
        assertError(text, "Value too large");
    }

    @Test
    void factorialValues() {
        assertThat(rad("!1")).isEqualTo(1);
        assertThat(rad("!10")).isEqualTo(3628800);
        assertThat(rad("!170")).isCloseTo(7.257415615307994e306, within(1e294));
    }

    // ---- other math errors ----

    @ParameterizedTest
    @ValueSource(strings = {"1/0", "5/(2-2)", "0/0", "1/sin(0)"})
    void divisionByZero(String text) {
        assertError(text, "Error: division by zero.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ln(0)", "ln((-)1)", "ln 0", "ln(1-1)"})
    void lnNeedsAPositiveValue(String text) {
        assertError(text, "Error: ln expects positive value");
    }

    // ---- input errors ----

    @ParameterizedTest
    @ValueSource(strings = {"(2+3", "((2+3)", "2*(3+4", "sin(0"})
    void missingClosingParenthesis(String text) {
        assertError(text, "missing ')'");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2+3)", "(2+3))", "2)"})
    void missingOpeningParenthesis(String text) {
        assertError(text, "Missing '('");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2+*3", "2(3)", "2 3", "*2", "+2", "-2", "()", "(2+)", "2!", "2sin(0)",
            "2(-)3", "2Pi", "(2)(3)", "1.2.3", ")2", "(-5)", "2--3"})
    void invalidSequence(String text) {
        assertError(text, "invalid sequence of operations");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2+", "2*", "2^", "sin", "(-)", "!", "2+(", "ln"})
    void mustEndWithANumber(String text) {
        assertError(text, "expression must end with a number");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2$3", "2+a", "abc", "2,5", "sine(0)", "sinPi", "pie", "exp(1)", "2=2",
            "2**3", "x", "x^2", "2×3", "[2]", "<script>"})
    void unrecognizedCharacters(String text) {
        // "2**3" is two known tokens, so it is an invalid sequence instead
        String expected = text.equals("2**3") ? "invalid sequence of operations"
                : "Unrecognized characters present in input";
        assertError(text, expected);
    }

    // ---- the text rules every input must have: trim, empty, length ----

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "     ", "\t", "\n", " \t \n ", " "})
    void rejectsEmptyAndWhitespaceOnly(String text) {
        assertError(text, "Enter an expression.");
    }

    @Test
    void rejectsNull() {
        assertThatThrownBy(() -> Calculator.evaluate(null, AngleMode.RADIANS))
                .isInstanceOf(CalcException.class).hasMessage("Enter an expression.");
    }

    @Test
    void trimsLeadingAndTrailingSpaces() {
        assertThat(rad("   2+3  ")).isEqualTo(5);
        assertThat(rad(" 2+3 ")).isEqualTo(5);
    }

    @Test
    void acceptsExactly200Characters() {
        String text = "1+".repeat(99) + "11";
        assertThat(text).hasSize(200);
        assertThat(rad(text)).isEqualTo(110);
    }

    @Test
    void rejects201Characters() {
        String text = "1+".repeat(100) + "1";
        assertThat(text).hasSize(201);
        assertError(text, "Expression must be 200 characters or fewer.");
    }

    @Test
    void lengthIsMeasuredAfterTrimming() {
        assertThat(rad("  " + "1+".repeat(99) + "11" + "  ")).isEqualTo(110);
    }

    @Test
    void deepNestingDoesNotCrash() {
        assertThat(rad("(".repeat(99) + "7" + ")".repeat(99))).isEqualTo(7);
        assertThat(rad("(-)".repeat(66) + "7")).isEqualTo(7);
    }

    // ---- the variable x (for graphs) ----

    @Test
    void xIsAVariableOnlyWhenAllowed() {
        Expression square = Calculator.parse("x^2", true);
        assertThat(square.evaluate(AngleMode.RADIANS, 3)).isEqualTo(9);
        assertThat(square.evaluate(AngleMode.RADIANS, -3)).isEqualTo(9);
        assertThat(Calculator.parse("SIN(X)", true).evaluate(AngleMode.DEGREES, 90))
                .isCloseTo(1, within(1e-12));
    }

    @Test
    void anUndefinedPointOfAGraphThrowsInsteadOfReturningInfinity() {
        Expression inverse = Calculator.parse("1/x", true);
        assertThat(inverse.evaluate(AngleMode.RADIANS, 4)).isEqualTo(0.25);
        assertThatThrownBy(() -> inverse.evaluate(AngleMode.RADIANS, 0))
                .isInstanceOf(CalcException.class).hasMessage("Error: division by zero.");
    }

    @Test
    void anExpressionCanBeEvaluatedManyTimes() {
        Expression e = Calculator.parse("2*x+1", true);
        for (int x = -50; x <= 50; x++) {
            assertThat(e.evaluate(AngleMode.RADIANS, x)).isEqualTo(2 * x + 1);
        }
    }
}
