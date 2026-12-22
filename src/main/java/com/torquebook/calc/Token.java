package com.torquebook.calc;

/**
 * One piece of an expression: a number, the variable x, an operator or a parenthesis.
 * A record is a small immutable class; Java writes the constructor and getters for us.
 * "number" is used only by NUMBER tokens and "op" only by OPERATOR tokens.
 */
record Token(Kind kind, double number, Op op) {

    enum Kind { NUMBER, VARIABLE, OPERATOR, LEFT_PAREN, RIGHT_PAREN }

    static Token number(double value) { return new Token(Kind.NUMBER, value, null); }

    static Token operator(Op op) { return new Token(Kind.OPERATOR, 0, op); }

    static Token of(Kind kind) { return new Token(kind, 0, null); }
}
