package com.torquebook.calc;

/**
 * Every operator the calculator knows, with the two facts the shunting-yard algorithm needs:
 * its precedence (a higher number binds tighter) and whether it is right-associative.
 *
 * Unary operators are written IN FRONT of their value: ln 5, sin(0), !5, (-)3.
 */
public enum Op {
    ADD(1, false, false),
    SUBTRACT(1, false, false),
    MULTIPLY(2, false, false),
    DIVIDE(2, false, false),
    POWER(3, false, true),     // right-associative: 2^3^2 = 2^(3^2) = 512
    NEGATE(4, true, false),    // written (-)
    FACTORIAL(4, true, false), // written !
    LN(4, true, false),
    SIN(4, true, false),
    COS(4, true, false),
    TAN(4, true, false);

    final int precedence;
    final boolean unary;
    final boolean rightAssociative;

    Op(int precedence, boolean unary, boolean rightAssociative) {
        this.precedence = precedence;
        this.unary = unary;
        this.rightAssociative = rightAssociative;
    }
}
