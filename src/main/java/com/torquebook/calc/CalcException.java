package com.torquebook.calc;

/**
 * A calculation could not be done (bad input, division by zero, result too large...). The
 * message is written for the user and is safe to show on the page.
 *
 * It is THROWN, never returned as text: a thrown error stops the calculation at once, so an
 * error message can never be fed into later math by mistake. (Like raising in Python.)
 */
public class CalcException extends RuntimeException {
    public CalcException(String message) { super(message); }
}
