package com.torquebook.calc;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * The expression calculator: text in, number out, or a CalcException with a message for the
 * user. Plain Java with no Spring and no database, so it can be tested on its own.
 *
 * Three steps: Tokenizer cuts the text into tokens; parse() checks their order and rearranges
 * them into Reverse Polish Notation with the shunting-yard algorithm; Expression.evaluate()
 * computes the answer with a stack.
 */
public final class Calculator {

    public static final int MAX_LENGTH = 200;

    private static final String INVALID_SEQUENCE = "invalid sequence of operations";

    private Calculator() {}

    /** Parses and evaluates an expression without a variable. */
    public static double evaluate(String text, AngleMode mode) {
        return parse(text, false).evaluate(mode);
    }

    /**
     * @param allowVariable true only for graphs: x is then the variable, and ! also has a value
     *                      between the whole numbers (see CalcMath.gammaFactorial).
     */
    public static Expression parse(String text, boolean allowVariable) {
        String trimmed = clean(text);
        if (trimmed.isEmpty()) {
            throw new CalcException("Enter an expression.");
        }
        if (trimmed.length() > MAX_LENGTH) {
            throw new CalcException("Expression must be " + MAX_LENGTH + " characters or fewer.");
        }
        return new Expression(toRpn(Tokenizer.tokenize(trimmed, allowVariable)), allowVariable);
    }

    /** The text without leading and trailing blanks (any Unicode space); null becomes "". */
    public static String clean(String text) {
        return text == null ? "" : text.replaceAll("^[\\s\\p{Z}]+|[\\s\\p{Z}]+$", "");
    }

    /**
     * Shunting-yard. Values go straight to the output. Operators wait on a stack until an
     * operator that binds less tightly arrives (or the expression ends); then they move to
     * the output. So in 2+3*4 the * leaves the stack before the +, giving 2 3 4 * +.
     *
     * "expectValue" is the order check: at each point we are waiting either for a value
     * (at the start, after an operator, after "(") or for a binary operator (after a value
     * or ")"). Anything else, such as 2+*3 or 2(3), is an invalid sequence.
     */
    private static List<Token> toRpn(List<Token> tokens) {
        List<Token> output = new ArrayList<>();
        Deque<Token> stack = new ArrayDeque<>();
        boolean expectValue = true;

        for (Token t : tokens) {
            switch (t.kind()) {
                case NUMBER:
                case VARIABLE:
                    require(expectValue);
                    output.add(t);
                    expectValue = false;
                    break;
                case LEFT_PAREN:
                    require(expectValue);
                    stack.push(t);
                    break;
                case RIGHT_PAREN:
                    require(!expectValue);
                    while (!stack.isEmpty() && stack.peek().kind() != Token.Kind.LEFT_PAREN) {
                        output.add(stack.pop());
                    }
                    if (stack.isEmpty()) {
                        throw new CalcException("Missing '('");
                    }
                    stack.pop(); // the "(" itself is dropped
                    break;
                default: // OPERATOR
                    if (t.op().unary) {
                        require(expectValue);   // a unary operator stands in front of its value
                        stack.push(t);
                    } else {
                        require(!expectValue);
                        while (!stack.isEmpty() && stack.peek().kind() == Token.Kind.OPERATOR
                                && goesFirst(stack.peek().op(), t.op())) {
                            output.add(stack.pop());
                        }
                        stack.push(t);
                        expectValue = true;
                    }
            }
        }

        if (expectValue) { // the text stopped where a value was still needed, e.g. "2+"
            throw new CalcException("expression must end with a number");
        }
        while (!stack.isEmpty()) {
            Token t = stack.pop();
            if (t.kind() == Token.Kind.LEFT_PAREN) {
                throw new CalcException("missing ')'");
            }
            output.add(t);
        }
        return output;
    }

    /** Must the operator waiting on the stack be applied before the one that just arrived? */
    private static boolean goesFirst(Op waiting, Op arriving) {
        return waiting.precedence > arriving.precedence
                || (waiting.precedence == arriving.precedence && !arriving.rightAssociative);
    }

    private static void require(boolean ok) {
        if (!ok) {
            throw new CalcException(INVALID_SEQUENCE);
        }
    }
}
