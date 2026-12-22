package com.torquebook.calc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Turns a function of x into a GraphPlot. Plain Java, like the rest of the engine.
 *
 * The Python version used matplotlib, which redraws the curve when the window is zoomed.
 * Here every request samples the function afresh across exactly the range asked for, so a
 * zoomed graph is as detailed as the first one.
 */
public final class GraphPlotter {

    /** How many steps across the picture. 600 steps on a 720-wide plot is about one per pixel. */
    static final int STEPS = 600;

    private GraphPlotter() {}

    public static GraphPlot plot(Expression function, AngleMode mode, double xMin, double xMax) {
        // 1. Sample. A point with no value (1/x at 0) becomes NaN, "not a number", and is skipped.
        double[] ys = new double[STEPS + 1];
        int skipped = 0;
        for (int i = 0; i <= STEPS; i++) {
            try {
                ys[i] = function.evaluate(mode, xAt(i, xMin, xMax));
            } catch (CalcException undefinedHere) {
                ys[i] = Double.NaN;
                skipped++;
            }
        }
        if (skipped == ys.length) {
            throw new CalcException("The function has no value anywhere between x = "
                    + CalcFormat.format(xMin) + " and x = " + CalcFormat.format(xMax) + ".");
        }

        // 2. Choose the y range to show.
        double[] range = yRange(ys);
        double yLow = range[0];
        double yHigh = range[1];
        double height = yHigh - yLow;

        // 3. Join the points into pieces. A piece ends at a skipped point, and where the curve
        //    jumps from beyond one edge to beyond the other (an asymptote, as in tan or 1/x):
        //    joining those two points would draw a vertical line that is not part of the curve.
        List<String> curves = new ArrayList<>();
        StringBuilder piece = new StringBuilder();
        double previous = Double.NaN;
        for (int i = 0; i <= STEPS; i++) {
            double y = ys[i];
            boolean jump = (previous > yHigh && y < yLow) || (previous < yLow && y > yHigh);
            if (Double.isNaN(y) || jump) {
                endPiece(curves, piece);
            }
            if (!Double.isNaN(y)) {
                // Far-away points are pulled in to just outside the frame; the frame clips them.
                double shown = Math.max(yLow - height, Math.min(yHigh + height, y));
                piece.append(number(xPixel(xAt(i, xMin, xMax), xMin, xMax))).append(',')
                        .append(number(yPixel(shown, yLow, yHigh))).append(' ');
            }
            previous = y;
        }
        endPiece(curves, piece);

        // 4. Grid lines and axes.
        List<GraphPlot.Tick> xTicks = new ArrayList<>();
        for (double v : ticks(xMin, xMax)) {
            xTicks.add(new GraphPlot.Tick(round(xPixel(v, xMin, xMax)), CalcFormat.format(v)));
        }
        List<GraphPlot.Tick> yTicks = new ArrayList<>();
        for (double v : ticks(yLow, yHigh)) {
            yTicks.add(new GraphPlot.Tick(round(yPixel(v, yLow, yHigh)), CalcFormat.format(v)));
        }
        Double xAxisAt = yLow <= 0 && 0 <= yHigh ? round(yPixel(0, yLow, yHigh)) : null;
        Double yAxisAt = xMin <= 0 && 0 <= xMax ? round(xPixel(0, xMin, xMax)) : null;

        return new GraphPlot(curves, xTicks, yTicks, xAxisAt, yAxisAt,
                CalcFormat.brief(yLow), CalcFormat.brief(yHigh), ys.length, skipped);
    }

    /**
     * The y range to show. Normally from the lowest to the highest value. But 1/x near 0 is in
     * the millions, and showing all of it would squash the rest of the curve flat. So the range
     * comes from the middle 90% of the values, widened by one and a half times its own height
     * on each side, and never beyond the real lowest and highest value.
     */
    static double[] yRange(double[] ys) {
        double[] values = Arrays.stream(ys).filter(y -> !Double.isNaN(y)).sorted().toArray();
        double min = values[0];
        double max = values[values.length - 1];
        double p5 = values[(int) Math.floor(0.05 * (values.length - 1))];
        double p95 = values[(int) Math.ceil(0.95 * (values.length - 1))];
        double middle = p95 - p5;
        double low = Math.max(min, p5 - 1.5 * middle);
        double high = Math.min(max, p95 + 1.5 * middle);
        if (high - low < 1e-12 * Math.max(1, Math.abs(high))) {
            // A flat line (y = 5): give it room above and below so it is not on the frame.
            double room = Math.max(1, Math.abs(high));
            return new double[] {low - room, high + room};
        }
        double margin = 0.05 * (high - low);
        return new double[] {low - margin, high + margin};
    }

    /**
     * Round numbers for the grid, about 8 of them: steps of 1, 2 or 5 times a power of ten
     * (0.2, 5, 100...), the way a person would label an axis.
     */
    static List<Double> ticks(double low, double high) {
        double rough = (high - low) / 8;
        double power = Math.pow(10, Math.floor(Math.log10(rough)));
        double fraction = rough / power;
        double step = (fraction <= 1 ? 1 : fraction <= 2 ? 2 : fraction <= 5 ? 5 : 10) * power;
        List<Double> ticks = new ArrayList<>();
        // Counting whole steps (k * step) avoids the drift of adding step again and again.
        for (long k = (long) Math.ceil(low / step); k * step <= high && ticks.size() < 30; k++) {
            ticks.add(k * step);
        }
        return ticks;
    }

    private static double xAt(int i, double xMin, double xMax) {
        return xMin + (xMax - xMin) * i / STEPS;
    }

    private static double xPixel(double x, double xMin, double xMax) {
        return GraphPlot.LEFT + (x - xMin) / (xMax - xMin) * (GraphPlot.RIGHT - GraphPlot.LEFT);
    }

    /** On a screen y grows downward, so the highest value gets the smallest pixel number. */
    private static double yPixel(double y, double yLow, double yHigh) {
        return GraphPlot.TOP + (yHigh - y) / (yHigh - yLow) * (GraphPlot.BOTTOM - GraphPlot.TOP);
    }

    private static void endPiece(List<String> curves, StringBuilder piece) {
        if (piece.length() > 0) {
            curves.add(piece.toString().trim());
            piece.setLength(0);
        }
    }

    private static double round(double pixel) {
        return Math.round(pixel * 10) / 10.0;
    }

    /** One decimal place and always a point, never a comma, whatever the computer's language. */
    private static String number(double pixel) {
        return String.format(Locale.ROOT, "%.1f", pixel);
    }
}
