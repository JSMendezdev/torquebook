package com.torquebook.accounts;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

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

    /**
     * Passwords that are long enough but are among the first an attacker tries (security review
     * 2, S2). Compared in lower case. A short list catches the worst; it is not a guarantee.
     */
    private static final Set<String> COMMON = Set.of(
            "1234567890", "12345678910", "123456789a", "0123456789", "0987654321", "1234567891",
            "1q2w3e4r5t", "1q2w3e4r5t6y", "q1w2e3r4t5", "qwertyuiop", "qwerty12345", "qwerty123456",
            "qwertyuiop123", "asdfghjkl;", "asdfghjkl123", "zxcvbnm123", "1qaz2wsx3edc",
            "password12", "password123", "password1234", "password12345", "password1!", "password123!",
            "passw0rd123", "p@ssw0rd123", "p@ssword123", "mypassword", "mypassword1", "password01",
            "passwordpassword", "changeme123", "changeme1234", "welcome123", "welcome1234", "welcome2026",
            "welcome2027", "letmein123", "letmein1234", "admin12345", "admin123456", "administrator",
            "administrator1", "iloveyou12", "iloveyou123", "sunshine123", "football123", "baseball123",
            "superman123", "princess123", "trustno1234", "abcdefghij", "abcdefghijk", "abcd123456",
            "abc1234567", "a123456789", "qazwsxedcrfv", "1111111111", "0000000000", "torquebook1",
            "torquebook123", "maintenance1", "maintenance123");

    /** True for a listed password, one made of a single repeated character, or the product's name. */
    static boolean isCommon(String password) {
        String p = password.toLowerCase(Locale.ROOT);
        return COMMON.contains(p) || p.chars().distinct().count() == 1 || p.equals("torquebook");
    }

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
        if (isCommon(password)) {
            throw new AccountRuleException("That password is too easy to guess. Choose a less common one.");
        }
    }
}
