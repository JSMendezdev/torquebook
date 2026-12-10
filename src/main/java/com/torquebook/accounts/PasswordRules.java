package com.torquebook.accounts;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * The password rules, in one place. Length matters most: a long password is hard to guess.
 * There are deliberately no "one capital, one digit, one symbol" rules, which current
 * guidance (NIST SP 800-63B) advises against because they produce predictable passwords.
 *
 * Passwords are NOT trimmed: a space is a legal character in a password.
 */
public final class PasswordRules {

    public static final int MIN_LENGTH = 10;
    /** BCrypt only reads the first 72 bytes of a password, so anything longer is refused. */
    public static final int MAX_BYTES = 72;

    private PasswordRules() {}

    /** Throws AccountRuleException with a message for the user if the password breaks a rule. */
    public static void check(String password, String username) {
        if (password == null || password.isBlank()) {
            throw new AccountRuleException("Password is required.");
        }
        if (password.length() < MIN_LENGTH) {
            throw new AccountRuleException("Password must be at least " + MIN_LENGTH + " characters.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new AccountRuleException("Password must be " + MAX_BYTES + " characters or fewer.");
        }
        if (username != null && !username.isEmpty()
                && password.toLowerCase(Locale.ROOT).contains(username.toLowerCase(Locale.ROOT))) {
            throw new AccountRuleException("Password must not contain the username.");
        }
    }
}
