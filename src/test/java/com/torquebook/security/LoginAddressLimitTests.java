package com.torquebook.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.torquebook.security.LoginAttemptsTests.ManualClock;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** Security review 2, S1: the per-address counting rules, with a clock the test moves by hand. */
class LoginAddressLimitTests {

    private final ManualClock clock = new ManualClock();
    private final LoginAddressLimit limit = new LoginAddressLimit(clock, 3);

    private void fail(String address, int times) {
        for (int i = 0; i < times; i++) limit.recordFailure(address);
    }

    @Test
    void theLimitBlocksOnlyTheAddressThatFailed() {
        fail("10.0.0.1", 2);
        assertThat(limit.isBlocked("10.0.0.1")).isFalse();
        fail("10.0.0.1", 1);
        assertThat(limit.isBlocked("10.0.0.1")).isTrue();
        assertThat(limit.isBlocked("10.0.0.2")).isFalse();
    }

    @Test
    void theBlockEndsWhenTheWindowEndsAndGuessingMeanwhileDoesNotExtendIt() {
        fail("10.0.0.1", 3);
        clock.advance(Duration.ofMinutes(10));
        fail("10.0.0.1", 50);
        clock.advance(Duration.ofMinutes(4).plusSeconds(59));
        assertThat(limit.isBlocked("10.0.0.1")).isTrue();
        clock.advance(Duration.ofSeconds(1));
        assertThat(limit.isBlocked("10.0.0.1")).isFalse();
        fail("10.0.0.1", 2);                                    // a fresh count afterwards
        assertThat(limit.isBlocked("10.0.0.1")).isFalse();
    }

    @Test
    void aFloodOfAddressesCannotGrowTheMapWithoutLimit() {
        for (int i = 0; i < LoginAddressLimit.MAX_TRACKED + 500; i++) limit.recordFailure("addr-" + i);
        assertThat(limit.tracked()).isLessThanOrEqualTo(LoginAddressLimit.MAX_TRACKED);
        clock.advance(Duration.ofMinutes(16));                  // old entries may now be dropped
        limit.recordFailure("late-comer");
        assertThat(limit.tracked()).isEqualTo(1);
    }

    @Test
    void aMissingAddressIsCountedLikeAnyOther() {
        fail(null, 3);
        assertThat(limit.isBlocked(null)).isTrue();
    }
}
