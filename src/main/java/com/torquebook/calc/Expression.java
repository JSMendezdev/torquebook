package com.torquebook.calc;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * An expression that has already been checked and put into Reverse Polish Notation (RPN):
 * "2+3*4" is stored as 2 3 4 * +. In RPN every operator comes after its values, so one pass
 * with a stack computes the answer and no precedence rules are needed any more.
 *
 * Built only by Calculator.parse. It can be evaluated many times (a graph evaluates the same
 * expression once for every x).
 */
public final class Expression {

    private final List<Token> rpn;

    /** True for a graph: ! then also has a value between the whole numbers (CalcMath.gammaFactorial). */
    private final boolean forGraph;

    Expression(List<Token> rpn, boolean forGraph) {
        this.rpn = List.copyOf(rpn);
        this.forGraph = forGraph;
    }

    /** For an expression without x. */
    public double evaluate(AngleMode mode) {
        return evaluate(mode, 0);
    }

    public double evaluate(AngleMode mode, double x) {
        Deque<Double> stack = new ArrayDeque<>();
        for (Token t : rpn) {
            switch (t.kind()) {
                case NUMBER:
                    stack.push(t.number());
                    break;
                case VARIABLE:
                    stack.push(x);
                    break;
                default: // OPERATOR: parentheses never reach the RPN list
                    if (t.op().unary) {
                        stack.push(applyUnary(t.op(), stack.pop(), mode, forGraph));
                    } else {
                        double right = stack.pop(); // pushed last, so it is the right-hand value
                        double left = stack.pop();
                        stack.push(applyBinary(t.op(), left, right));
                    }
            }
        }
        return CalcMath.finite(stack.pop());
    }

    private static double applyBinary(Op op, double left, double right) {
        switch (op) {
            case ADD: return CalcMath.add(left, right);
            case SUBTRACT: return CalcMath.subtract(left, right);
            case MULTIPLY: return CalcMath.multiply(left, right);
            case DIVIDE: return CalcMath.divide(left, right);
            default: return CalcMath.power(left, right);
        }
    }

    private static double applyUnary(Op op, double value, AngleMode mode, boolean forGraph) {
        switch (op) {
            case NEGATE: return -value;
            case FACTORIAL: return forGraph ? CalcMath.gammaFactorial(value) : CalcMath.factorial(value);
            case LN: return CalcMath.ln(value);
            case SIN: return CalcMath.sin(value, mode);
            case COS: return CalcMath.cos(value, mode);
            default: return CalcMath.tan(value, mode);
        }
    }
}
