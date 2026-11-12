package com.torquebook.org;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NameRulesTests {

    @Test
    void trimsLeadingAndTrailingSpaces() {
        assertThat(NameRules.normalize("   Garage  ")).isEqualTo("Garage");
    }

    @Test
    void keepsInnerSpaces() {
        assertThat(NameRules.normalize(" Bay  A ")).isEqualTo("Bay  A");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "     ", "\t", "\n", " \t \n "})
    void rejectsEmptyAndWhitespaceOnly(String raw) {
        assertThatThrownBy(() -> NameRules.normalize(raw)).isInstanceOf(InvalidNameException.class);
    }

    @Test
    void rejectsNull() {
        assertThatThrownBy(() -> NameRules.normalize(null)).isInstanceOf(InvalidNameException.class);
    }

    @Test
    void acceptsExactly100Characters() {
        assertThat(NameRules.normalize("x".repeat(100))).hasSize(100);
    }

    @Test
    void rejects101Characters() {
        assertThatThrownBy(() -> NameRules.normalize("x".repeat(101)))
                .isInstanceOf(InvalidNameException.class);
    }

    @Test
    void lengthIsMeasuredAfterTrimming() {
        assertThat(NameRules.normalize("  " + "x".repeat(100) + "  ")).hasSize(100);
    }

    @Test
    void keyIgnoresLetterCase() {
        assertThat(NameRules.key("Garage")).isEqualTo(NameRules.key("gARAGE"));
    }

    // ---- non-breaking and other Unicode spaces (review flag: strip() missed these) ----
    @ParameterizedTest
    @ValueSource(strings = {"\u00A0", "\u00A0\u00A0", " \u00A0 ", "\u2007", "\u202F", "\u2003"})
    void rejectsNamesMadeOnlyOfUnicodeSpaces(String raw) {
        assertThatThrownBy(() -> NameRules.normalize(raw)).isInstanceOf(InvalidNameException.class);
    }

    @Test
    void trimsNonBreakingSpacesAroundAName() {
        assertThat(NameRules.normalize("\u00A0Garage\u00A0")).isEqualTo("Garage");
    }

    // ---- field labels ----
    @Test
    void messagesNameTheField() {
        assertThatThrownBy(() -> NameRules.normalize(" ", "Equipment code"))
                .hasMessage("Equipment code is required.");
        assertThatThrownBy(() -> NameRules.normalize("x".repeat(101), "Equipment code"))
                .hasMessage("Equipment code must be 100 characters or fewer.");
        assertThatThrownBy(() -> NameRules.normalize("")).hasMessage("Name is required.");
    }

    // ---- optional text ----
    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\t", "\u00A0"})
    void optionalBlankBecomesNull(String raw) {
        assertThat(NameRules.normalizeOptional(raw, "Model")).isNull();
    }

    @Test
    void optionalNullStaysNull() {
        assertThat(NameRules.normalizeOptional(null, "Model")).isNull();
    }

    @Test
    void optionalIsTrimmedAndLengthChecked() {
        assertThat(NameRules.normalizeOptional("  AC-200 ", "Model")).isEqualTo("AC-200");
        assertThat(NameRules.normalizeOptional("x".repeat(100), "Model")).hasSize(100);
        assertThatThrownBy(() -> NameRules.normalizeOptional("x".repeat(101), "Model"))
                .isInstanceOf(InvalidNameException.class)
                .hasMessage("Model must be 100 characters or fewer.");
    }
}
