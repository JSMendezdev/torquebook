package com.torquebook.calc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The graph's math: sampling, gaps, the y range, the grid, and factorial between whole numbers. */
class GraphPlotterTests {

    private static GraphPlot plot(String fn, double from, double to) {
        return GraphPlotter.plot(Calculator.parse(fn, true), AngleMode.RADIANS, from, to);
    }

    // ---- sampling and gaps ----

    @Test
    void aSmoothFunctionIsOneUnbrokenCurve() {
        GraphPlot p = plot("x^2", -10, 10);
        assertThat(p.samples()).isEqualTo(601);
        assertThat(p.skipped()).isZero();
        assertThat(p.curves()).hasSize(1);
        assertThat(p.curves().get(0).split(" ")).hasSize(601);
        assertThat(p.yLow()).isEqualTo("-5");     // 0 to 100, with a 5% margin
        assertThat(p.yHigh()).isEqualTo("105");
        assertThat(p.xAxisAt()).isNotNull();
        assertThat(p.yAxisAt()).isEqualTo(430.0); // x = 0 is in the middle of the frame (70 to 790)
    }

    @Test
    void theCurveStartsAndEndsAtTheEdgesOfTheFrame() {
        String[] points = plot("x", -10, 10).curves().get(0).split(" ");
        assertThat(points[0]).startsWith("70.0,");
        assertThat(points[600]).startsWith("790.0,");
        assertThat(points[300]).startsWith("430.0,");
        // y = x rises, and on a screen "up" is a smaller y number
        double first = Double.parseDouble(points[0].split(",")[1]);
        double last = Double.parseDouble(points[600].split(",")[1]);
        assertThat(first).isGreaterThan(last);
    }

    @Test
    void anUndefinedPointIsSkippedAndSplitsTheCurve() {
        GraphPlot p = plot("1/x", -10, 10);
        assertThat(p.skipped()).isEqualTo(1);     // x = 0
        assertThat(p.curves()).hasSize(2);
    }

    @Test
    void aFunctionDefinedOnOnlyPartOfTheRangeIsDrawnThere() {
        GraphPlot p = plot("ln(x)", -10, 10);
        assertThat(p.skipped()).isEqualTo(301);   // x from -10 up to and including 0
        assertThat(p.curves()).hasSize(1);
        assertThat(p.curves().get(0).split(" ")).hasSize(300);
    }

    @Test
    void aFunctionWithNoValueAnywhereIsAnError() {
        assertThatThrownBy(() -> plot("ln(x)", -10, -1)).isInstanceOf(CalcException.class)
                .hasMessage("The function has no value anywhere between x = -10 and x = -1.");
        assertThatThrownBy(() -> plot("1/(x-x)", -10, 10)).isInstanceOf(CalcException.class);
    }

    @Test
    void anAsymptoteIsNotJoinedByAVerticalLine() {
        // tan has no value at +-Pi/2, +-3Pi/2, +-5Pi/2: six breaks, seven pieces
        assertThat(plot("tan(x)", -10, 10).curves()).hasSize(7);
    }

    @Test
    void hugeValuesNearAnAsymptoteDoNotSquashTheRest() {
        GraphPlot p = plot("1/x", -10, 10);
        // 1/x reaches +-30 next to zero; the view is kept to the part where the curve is readable
        assertThat(Double.parseDouble(p.yHigh())).isBetween(2.0, 15.0);
        assertThat(Double.parseDouble(p.yLow())).isBetween(-15.0, -2.0);
        for (String piece : p.curves()) {
            for (String point : piece.split(" ")) {
                assertThat(Double.parseDouble(point.split(",")[1])).isBetween(-2000.0, 2500.0);
            }
        }
    }

    @Test
    void aFlatLineGetsRoomAboveAndBelow() {
        GraphPlot five = plot("5+0*x", -10, 10);
        assertThat(five.yLow()).isEqualTo("0");
        assertThat(five.yHigh()).isEqualTo("10");
        GraphPlot zero = plot("0*x", -10, 10);
        assertThat(zero.yLow()).isEqualTo("-1");
        assertThat(zero.yHigh()).isEqualTo("1");
    }

    @Test
    void theModeAppliesToTheGraph() {
        GraphPlot degrees = GraphPlotter.plot(Calculator.parse("sin(x)", true), AngleMode.DEGREES, 0, 360);
        assertThat(degrees.yLow()).isEqualTo("-1.1");
        assertThat(degrees.yHigh()).isEqualTo("1.1");
        // in radians, 0 to 360 is many waves, with the same height
        assertThat(plot("sin(x)", 0, 360).yHigh()).isEqualTo("1.1");
        assertThat(plot("sin(x)", 0, 360).yLow()).isEqualTo("-1.1");
    }

    @Test
    void zoomingInSamplesAgainSoTheCurveKeepsItsDetail() {
        // The same 601 points, whether the range is 20 wide or a thousandth of that.
        assertThat(plot("sin(x)", -10, 10).curves().get(0).split(" ")).hasSize(601);
        assertThat(plot("sin(x)", 1, 1.02).curves().get(0).split(" ")).hasSize(601);
        // sin(1/x) wiggles faster and faster toward 0: zoomed in, the wiggles are resolved
        assertThat(plot("sin(1/x)", 0.01, 0.02).skipped()).isZero();
    }

    @Test
    void everyCoordinateIsAPlainNumberWithAPoint() {
        for (String fn : List.of("x^2", "1/x", "tan(x)", "e^x", "!x", "x^9")) {
            for (String piece : plot(fn, -10, 10).curves()) {
                assertThat(piece).as(fn).matches("(-?\\d+\\.\\d,-?\\d+\\.\\d ?)+");
            }
        }
    }

    // ---- the grid ----

    @Test
    void gridNumbersAreRound() {
        assertThat(GraphPlotter.ticks(-10, 10)).containsExactly(-10.0, -5.0, 0.0, 5.0, 10.0);
        assertThat(GraphPlotter.ticks(-5, 105)).containsExactly(0.0, 20.0, 40.0, 60.0, 80.0, 100.0);
        assertThat(GraphPlotter.ticks(0, 360)).containsExactly(0.0, 50.0, 100.0, 150.0, 200.0, 250.0, 300.0, 350.0);
        assertThat(GraphPlotter.ticks(1, 1.02).size()).isBetween(3, 12);
        assertThat(GraphPlotter.ticks(-999999, 999999)).containsExactly(-500000.0, 0.0, 500000.0);
    }

    @Test
    void gridLabelsHaveNoRoundingNoise() {
        GraphPlot p = plot("x", 0, 1);
        assertThat(p.xTicks()).extracting(GraphPlot.Tick::label)
                .containsExactly("0", "0.2", "0.4", "0.6", "0.8", "1");   // not 0.6000000000000001
        assertThat(p.xTicks().get(0).at()).isEqualTo(70.0);
        assertThat(p.xTicks().get(5).at()).isEqualTo(790.0);
    }

    @Test
    void anAxisIsDrawnOnlyWhenZeroIsInView() {
        GraphPlot p = plot("x^2+50", 5, 10);
        assertThat(p.xAxisAt()).isNull();
        assertThat(p.yAxisAt()).isNull();
    }

    // ---- factorial between the whole numbers (gamma) ----

    @ParameterizedTest
    @CsvSource({"0, 1", "1, 1", "5, 120", "10, 3628800", "0.5, 0.886226925452758", "4.5, 52.34277778455352",
            "-0.5, 1.772453850905516", "1.5, 1.329340388179137", "-1.5, -3.544907701811032"})
    void gammaFactorial(double n, double expected) {
        assertThat(CalcMath.gammaFactorial(n)).isCloseTo(expected, within(Math.abs(expected) * 1e-12));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-1, -2, -3, -100})
    void gammaFactorialHasNoValueAtNegativeWholeNumbers(double n) {
        assertThatThrownBy(() -> CalcMath.gammaFactorial(n)).isInstanceOf(CalcException.class).hasMessage("Domain Error");
    }

    @ParameterizedTest
    @ValueSource(doubles = {170.5, 171, 1000, 1e300})
    void gammaFactorialStopsAtTheSameLimit(double n) {
        assertThatThrownBy(() -> CalcMath.gammaFactorial(n)).isInstanceOf(CalcException.class).hasMessage("Value too large");
    }

    @Test
    void onlyAGraphUsesTheSmoothFactorial() {
        assertThat(Calculator.parse("!x", true).evaluate(AngleMode.RADIANS, 0.5)).isCloseTo(0.886226925452758, within(1e-12));
        assertThat(Calculator.parse("!x", true).evaluate(AngleMode.RADIANS, 5)).isEqualTo(120);
        // The calculator keeps its rule: whole numbers from 0 only.
        assertThatThrownBy(() -> Calculator.evaluate("!0.5", AngleMode.RADIANS)).hasMessage("Domain Error");
    }

    @Test
    void theFactorialGraphHasGapsOnlyAtTheNegativeWholeNumbers() {
        GraphPlot p = plot("!x", -4, 4);
        assertThat(p.skipped()).isEqualTo(4);   // -4, -3, -2, -1
        assertThat(p.curves().size()).isGreaterThanOrEqualTo(4);
    }

    // ---- the x range and the zoom links ----

    @Test
    void emptyBoxesMeanMinusTenToTen() {
        assertThat(GraphRange.of("", "")).isEqualTo(GraphRange.DEFAULT);
        assertThat(GraphRange.of(null, "  ").minText()).isEqualTo("-10");
        assertThat(GraphRange.of(" -2.50 ", "\u00A03\u00A0").minText()).isEqualTo("-2.5");
        assertThat(GraphRange.of("-2.5", "3").maxText()).isEqualTo("3");
        assertThat(GraphRange.of("", "100").minText()).isEqualTo("-10");
        assertThat(GraphRange.of(".5", "1").minText()).isEqualTo("0.5");
    }

    @Test
    void zoomAndMove() {
        GraphRange r = GraphRange.of("-10", "10");
        assertThat(r.zoomIn().minText() + " " + r.zoomIn().maxText()).isEqualTo("-5 5");
        assertThat(r.zoomOut().minText() + " " + r.zoomOut().maxText()).isEqualTo("-20 20");
        assertThat(r.left().minText() + " " + r.left().maxText()).isEqualTo("-20 0");
        assertThat(r.right().minText() + " " + r.right().maxText()).isEqualTo("0 20");
        GraphRange odd = GraphRange.of("1", "4");
        assertThat(odd.zoomIn().minText() + " " + odd.zoomIn().maxText()).isEqualTo("1.75 3.25");
    }

    @Test
    void zoomingInAndOutAgainReturnsToTheStart() {
        GraphRange r = GraphRange.of("-10", "10");
        GraphRange back = r;
        for (int i = 0; i < 7; i++) back = back.zoomIn();
        assertThat(back.minText() + " " + back.maxText()).isEqualTo("-0.078125 0.078125");
        for (int i = 0; i < 7; i++) back = back.zoomOut();
        assertThat(back.minText()).isEqualTo("-10");
        assertThat(back.maxText()).isEqualTo("10");
        // Deeper than that, the 6-decimal rounding of the links shows: close, not identical.
        for (int i = 0; i < 12; i++) back = back.zoomIn();
        for (int i = 0; i < 12; i++) back = back.zoomOut();
        assertThat(back.min().doubleValue()).isCloseTo(-10, within(0.01));
        assertThat(back.max().doubleValue()).isCloseTo(10, within(0.01));
        assertThat(r.left().right().minText()).isEqualTo("-10");
    }

    @Test
    void theLinksStopAtTheLimits() {
        assertThat(GraphRange.of("-600000", "600000").zoomOut()).isNull();
        assertThat(GraphRange.of("999990", "999999").right()).isNull();
        assertThat(GraphRange.of("-999999", "-999990").left()).isNull();
        assertThat(GraphRange.of("0", "0.0001").zoomIn()).isNull();
        assertThat(GraphRange.of("-999999", "999999").zoomIn()).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "1e3", "1,5", "1000000", "--1", "+1", "1.", "1.1234567", "x", "<b>", "1 0", "NaN"})
    void aBadRangeNumberIsRefused(String raw) {
        assertThatThrownBy(() -> GraphRange.of(raw, "10")).as(raw).isInstanceOf(CalcException.class)
                .hasMessageStartingWith("\"x from\" must be a number between -999999 and 999999");
        assertThatThrownBy(() -> GraphRange.of("-2000000", raw)).isInstanceOf(CalcException.class)
                .hasMessageStartingWith("\"x from\"");
        assertThatThrownBy(() -> GraphRange.of("-10", raw)).isInstanceOf(CalcException.class)
                .hasMessageStartingWith("\"x to\" must be a number");
    }

    @Test
    void aVeryLongRangeNumberIsRefused() {
        assertThatThrownBy(() -> GraphRange.of("1".repeat(101), "10")).isInstanceOf(CalcException.class);
    }

    @ParameterizedTest
    @CsvSource({"10, -10", "5, 5", "0, 0", "10, ''", "'', -10", "-10, -10.0"})
    void fromMustBeLessThanTo(String from, String to) {
        assertThatThrownBy(() -> GraphRange.of(from, to)).isInstanceOf(CalcException.class)
                .hasMessage("\"x from\" must be less than \"x to\".");
    }

    @Test
    void aRangeTooNarrowToDrawIsRefused() {
        assertThatThrownBy(() -> GraphRange.of("1", "1.00001")).isInstanceOf(CalcException.class)
                .hasMessage("The x range must be at least 0.0001 wide.");
        assertThat(GraphRange.of("1", "1.0001")).isNotNull();
    }
}
