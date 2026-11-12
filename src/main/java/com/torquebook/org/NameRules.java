package com.torquebook.org;

import java.util.Locale;

/** The text rules from REQUIREMENTS.md "Input validation rules", in one place. */
public final class NameRules {

    public static final int MAX_LENGTH = 100;

    private NameRules() {}

    /** Trims, then rejects empty/whitespace-only and over-length names. Returns the clean name. */
    public static String normalize(String raw) {
        return normalize(raw, "Name");
    }

    /** Same rules, with the field's label in the message (e.g. "Equipment code is required."). */
    public static String normalize(String raw, String label) {
        String value = trim(raw);
        if (value.isEmpty()) {
            throw new InvalidNameException(label + " is required.");
        }
        checkLength(value, label);
        return value;
    }

    /** For optional text: blank becomes null (stored as SQL NULL), otherwise trimmed and length-checked. */
    public static String normalizeOptional(String raw, String label) {
        String value = trim(raw);
        if (value.isEmpty()) {
            return null;
        }
        checkLength(value, label);
        return value;
    }

    /** The case-insensitive form used to detect duplicates. */
    public static String key(String normalizedName) {
        return normalizedName.toLowerCase(Locale.ROOT);
    }

    private static void checkLength(String value, String label) {
        if (value.length() > MAX_LENGTH) {
            throw new InvalidNameException(label + " must be " + MAX_LENGTH + " characters or fewer.");
        }
    }

    /**
     * Removes leading and trailing blanks. String.strip() alone misses the non-breaking space
     * (what a browser sends for a pasted "&nbsp;"), so a name made only of those would have
     * counted as non-empty. This treats every Unicode space or whitespace character as blank.
     */
    private static String trim(String raw) {
        if (raw == null) {
            return "";
        }
        int start = 0;
        int end = raw.length();
        while (start < end && isBlank(raw.charAt(start))) start++;
        while (end > start && isBlank(raw.charAt(end - 1))) end--;
        return raw.substring(start, end);
    }

    private static boolean isBlank(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }
}
