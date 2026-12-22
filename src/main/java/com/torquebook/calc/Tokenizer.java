package com.torquebook.calc;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Step 1 of a calculation: cut the text into tokens. "2+sin(Pi)" becomes
 * [2] [+] [sin] [(] [3.14159...] [)].
 */
final class Tokenizer {

    /**
     * One token, tried at the current position. Each (...) group is one kind of token:
     * 1 blanks (skipped), 2 a number (12, 3.5, .5), 3 the negative sign "(-)", 4 a word,
     * 5 a one-character operator or parenthesis. "(-)" must be tried before "(".
     */
    private static final Pattern TOKEN = Pattern.compile(
            "([\\s\\p{Z}]+)|(\\d+\\.?\\d*|\\.\\d+)|(\\(-\\))|([A-Za-z]+)|([-+*/^!()])");

    static final String UNRECOGNIZED = "Unrecognized characters present in input";

    private Tokenizer() {}

    /** @param allowVariable true only for graphs, where the letter x is the variable. */
    static List<Token> tokenize(String text, boolean allowVariable) {
        List<Token> tokens = new ArrayList<>();
        Matcher m = TOKEN.matcher(text);
        int position = 0;
        while (position < text.length()) {
            m.region(position, text.length());
            if (!m.lookingAt()) {            // nothing we know starts here: do not guess
                throw new CalcException(UNRECOGNIZED);
            }
            if (m.group(2) != null) {
                tokens.add(Token.number(Double.parseDouble(m.group(2))));
            } else if (m.group(3) != null) {
                tokens.add(Token.operator(Op.NEGATE));
            } else if (m.group(4) != null) {
                tokens.add(word(m.group(4), allowVariable));
            } else if (m.group(5) != null) {
                tokens.add(symbol(m.group(5).charAt(0)));
            }
            position = m.end();
        }
        return tokens;
    }

    /**
     * A run of letters must be exactly one known word, in any capitalization (SIN, Sin, sin).
     * "sine" is rejected rather than read as sin(e).
     */
    private static Token word(String word, boolean allowVariable) {
        switch (word.toLowerCase(Locale.ROOT)) {
            case "ln": return Token.operator(Op.LN);
            case "sin": return Token.operator(Op.SIN);
            case "cos": return Token.operator(Op.COS);
            case "tan": return Token.operator(Op.TAN);
            case "pi": return Token.number(Math.PI);
            case "e": return Token.number(Math.E);
            case "x":
                if (allowVariable) {
                    return Token.of(Token.Kind.VARIABLE);
                }
                throw new CalcException(UNRECOGNIZED);
            default: throw new CalcException(UNRECOGNIZED);
        }
    }

    private static Token symbol(char c) {
        switch (c) {
            case '+': return Token.operator(Op.ADD);
            case '-': return Token.operator(Op.SUBTRACT);
            case '*': return Token.operator(Op.MULTIPLY);
            case '/': return Token.operator(Op.DIVIDE);
            case '^': return Token.operator(Op.POWER);
            case '!': return Token.operator(Op.FACTORIAL);
            case '(': return Token.of(Token.Kind.LEFT_PAREN);
            default: return Token.of(Token.Kind.RIGHT_PAREN);
        }
    }
}
