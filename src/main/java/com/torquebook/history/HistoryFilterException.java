package com.torquebook.history;

/** A date typed in the history filter is not usable; the message is shown to the user. */
public class HistoryFilterException extends RuntimeException {
    public HistoryFilterException(String message) { super(message); }
}
