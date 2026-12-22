package com.torquebook.calc;

import java.util.List;

/**
 * A finished graph as plain data, ready for the page to draw as SVG. All positions are already
 * in picture units (the picture is WIDTH wide and HEIGHT high, and y grows downward as on a
 * screen), so the page only copies numbers into lines.
 *
 * @param curves   the curve, as one or more unbroken pieces; each is a list of "x,y" points
 * @param xTicks   the grid lines and numbers along the bottom
 * @param yTicks   the grid lines and numbers up the left side
 * @param xAxisAt  where the horizontal axis (y = 0) is drawn, or null if 0 is not in view
 * @param yAxisAt  where the vertical axis (x = 0) is drawn, or null if 0 is not in view
 * @param yLow     the lowest y value in view, as text
 * @param yHigh    the highest y value in view, as text
 * @param samples  how many x values were tried
 * @param skipped  how many of them had no value (division by zero, ln of a negative number...)
 */
public record GraphPlot(List<String> curves, List<Tick> xTicks, List<Tick> yTicks,
                        Double xAxisAt, Double yAxisAt, String yLow, String yHigh,
                        int samples, int skipped) {

    public static final int WIDTH = 800;
    public static final int HEIGHT = 500;
    /** The frame around the plotting area; the left and bottom margins hold the numbers. */
    public static final int LEFT = 70, RIGHT = 790, TOP = 10, BOTTOM = 470;

    /** One grid line with its number. */
    public record Tick(double at, String label) {
    }
}
