package com.torquebook.org;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SearchTextTests {

    @Test
    void emptyOrNullSearchMatchesEverything() {
        assertThat(SearchText.containsPattern(null)).isEqualTo("%%");
        assertThat(SearchText.containsPattern("   ")).isEqualTo("%%");
    }

    @Test
    void searchIsTrimmedAndLowerCased() {
        assertThat(SearchText.containsPattern("  Bay A ")).isEqualTo("%bay a%");
    }

    @Test
    void wildcardCharactersAreEscapedSoTheyMatchAsText() {
        assertThat(SearchText.containsPattern("100%")).isEqualTo("%100!%%");
        assertThat(SearchText.containsPattern("a_b")).isEqualTo("%a!_b%");
        assertThat(SearchText.containsPattern("wow!")).isEqualTo("%wow!!%");
    }

    @Test
    void searchIsCappedAt100Characters() {
        assertThat(SearchText.clean("x".repeat(500))).hasSize(100);
        assertThat(SearchText.containsPattern("x".repeat(500))).hasSize(102);
    }

    @Test
    void cleanNeverReturnsNull() {
        assertThat(SearchText.clean(null)).isEmpty();
    }
}
