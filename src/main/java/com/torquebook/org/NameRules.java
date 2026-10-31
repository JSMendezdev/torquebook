package com.torquebook.org;

import java.util.Locale;

/** The text rules from REQUIREMENTS.md "Input validation rules", in one place. */
public final class NameRules {

    public static final int MAX_LENGTH = 100;

    private NameRules() {}

    /** Trims, then rejects empty/whitespace-only and over-length names. Returns the clean name. */
    public static String normalize(String raw) {
        String name = raw == null ? "" : raw.strip(); // strip() also removes tabs/newlines
        if (name.isEmpty()) {
            throw new InvalidNameException("Name is required.");
        }
        if (name.length() > MAX_LENGTH) {
            throw new InvalidNameException("Name must be " + MAX_LENGTH + " characters or fewer.");
        }
        return name;
    }

    /** The case-insensitive form used to detect duplicates. */
    public static String key(String normalizedName) {
        return normalizedName.toLowerCase(Locale.ROOT);
    }
}
