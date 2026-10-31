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
}
