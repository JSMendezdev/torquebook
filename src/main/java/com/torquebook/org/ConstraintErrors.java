package com.torquebook.org;

import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;

/** Tells WHICH database rule an integrity error broke, by the constraint's name. */
public final class ConstraintErrors {

    private ConstraintErrors() {}

    /** True if the database error names the given constraint (H2 and PostgreSQL both do). */
    public static boolean violates(DataIntegrityViolationException e, String constraintName) {
        String detail = String.valueOf(e.getMostSpecificCause().getMessage()).toLowerCase(Locale.ROOT);
        return detail.contains(constraintName.toLowerCase(Locale.ROOT));
    }
}
