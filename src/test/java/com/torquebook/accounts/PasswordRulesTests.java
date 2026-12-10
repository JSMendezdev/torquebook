package com.torquebook.accounts;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** The password rules by themselves: no Spring, no database. */
class PasswordRulesTests {

    private static void refused(String password, String message) {
        assertThatThrownBy(() -> PasswordRules.check(password, "jo.smith"))
                .isInstanceOf(AccountRuleException.class).hasMessage(message);
    }

    @Test
    void missingOrBlankIsRefused() {
        refused(null, "Password is required.");
        refused("", "Password is required.");
        refused("            ", "Password is required.");
    }

    @Test
    void shorterThanTenIsRefusedAndTenIsAccepted() {
        refused("ninechars", "Password must be at least 10 characters.");
        assertThatCode(() -> PasswordRules.check("tencharsok", "jo.smith")).doesNotThrowAnyException();
    }

    @Test
    void longerThan72BytesIsRefusedAnd72IsAccepted() {
        refused("x".repeat(73), "Password must be 72 characters or fewer.");
        assertThatCode(() -> PasswordRules.check("x".repeat(72), "jo.smith")).doesNotThrowAnyException();
        // 37 two-byte letters are 74 bytes: too long for BCrypt even though only 37 characters.
        refused("é".repeat(37), "Password must be 72 characters or fewer.");
    }

    @Test
    void containingTheUsernameInAnyCaseIsRefused() {
        refused("xxJO.SMITHxx1", "Password must not contain the username.");
        refused("jo.smith-2026", "Password must not contain the username.");
    }

    @Test
    void spacesInsideAreAllowedAndNothingIsTrimmed() {
        assertThatCode(() -> PasswordRules.check("four words with spaces", "jo.smith")).doesNotThrowAnyException();
    }
}
