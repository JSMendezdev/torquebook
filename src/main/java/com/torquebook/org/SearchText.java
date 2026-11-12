package com.torquebook.org;

import java.util.Locale;

/** Turns what a user typed in a search box into a safe, case-insensitive "contains" pattern. */
public final class SearchText {

    public static final int MAX_LENGTH = 100;

    private SearchText() {}

    /** Trimmed and capped at 100 characters; null becomes "". Safe to show back in the box. */
    public static String clean(String raw) {
        String q = raw == null ? "" : raw.strip();
        return q.length() > MAX_LENGTH ? q.substring(0, MAX_LENGTH) : q;
    }

    /**
     * The pattern for SQL LIKE ... ESCAPE '!'. In LIKE, % means "anything" and _ means "any one
     * character", so if the user types them they are escaped and matched as ordinary text.
     * The value is still passed as a bound parameter, never glued into the SQL.
     */
    public static String containsPattern(String raw) {
        String q = clean(raw).toLowerCase(Locale.ROOT)
                .replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return "%" + q + "%";
    }
}
