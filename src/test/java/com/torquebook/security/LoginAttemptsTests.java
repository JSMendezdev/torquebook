package com.torquebook.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/** Security review C1: the counting and timing rules, with a clock the test moves by hand. */
class LoginAttemptsTests {

    /** A clock that stands still until the test moves it, so time-based rules can be tested. */
    static class ManualClock extends Clock {
        Instant now = Instant.parse("2026-11-29T12:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
        void advance(Duration d) { now = now.plus(d); }
    }

    private final ManualClock clock = new ManualClock();
    private final LoginAttempts attempts = new LoginAttempts(clock);

    private void fail(String user, int times) {
        for (int i = 0; i < times; i++) attempts.recordFailure(user);
    }

    @Test
    void fourFailuresAreAllowedAndTheFifthLocks() {
        fail("demo.tech", 4);
        assertThat(attempts.isLocked("demo.tech")).isFalse();
        fail("demo.tech", 1);
        assertThat(attempts.isLocked("demo.tech")).isTrue();
        assertThat(attempts.isLocked("demo.admin")).isFalse();   // other usernames are not affected
    }

    @Test
    void theLockEndsAfterFifteenMinutesAndAttemptsWhileLockedDoNotExtendIt() {
        fail("demo.tech", 5);
        clock.advance(Duration.ofMinutes(10));
        fail("demo.tech", 20);                                     // still guessing while locked
        clock.advance(Duration.ofMinutes(4).plusSeconds(59));
        assertThat(attempts.isLocked("demo.tech")).isTrue();
        clock.advance(Duration.ofSeconds(1));                      // exactly 15 minutes after locking
        assertThat(attempts.isLocked("demo.tech")).isFalse();
        fail("demo.tech", 1);                                      // a fresh count starts
        assertThat(attempts.isLocked("demo.tech")).isFalse();
    }

    @Test
    void failuresSpreadOverMoreThanTheWindowDoNotAddUp() {
        fail("demo.tech", 4);
        clock.advance(LoginAttempts.WINDOW);
        fail("demo.tech", 4);
        assertThat(attempts.isLocked("demo.tech")).isFalse();
        fail("demo.tech", 1);
        assertThat(attempts.isLocked("demo.tech")).isTrue();
    }

    @Test
    void aSuccessfulLoginClearsTheCount() {
        fail("demo.tech", 4);
        attempts.recordSuccess("demo.tech");
        fail("demo.tech", 4);
        assertThat(attempts.isLocked("demo.tech")).isFalse();
    }

    @Test
    void lettersCaseAndSpacesDoNotGiveExtraTries() {
        fail("demo.tech", 2);
        fail(" DEMO.TECH ", 2);
        fail("Demo.Tech", 1);
        assertThat(attempts.isLocked("demo.tech")).isTrue();
        attempts.recordFailure(null);                              // a request with no username field
        assertThat(attempts.isLocked(null)).isFalse();
    }

    @Test
    void unknownUsernamesAreCountedTheSameWay() {
        fail("nobody.here", 5);
        assertThat(attempts.isLocked("nobody.here")).isTrue();
    }

    @Test
    void aFloodOfMadeUpNamesCannotGrowMemoryForeverAndKeepsActiveLocks() {
        fail("demo.tech", 5);
        for (int i = 0; i < LoginAttempts.MAX_TRACKED + 500; i++) {
            attempts.recordFailure("made-up-" + i);
        }
        assertThat(attempts.tracked()).isLessThanOrEqualTo(LoginAttempts.MAX_TRACKED);
        assertThat(attempts.isLocked("demo.tech")).isTrue();
    }

    @Test
    void veryLongUsernamesAreCappedSoTheyCannotDodgeTheCount() {
        String base = "x".repeat(100);
        fail(base + "a", 3);
        fail(base + "b", 2);                                       // same first 100 characters
        assertThat(attempts.isLocked(base)).isTrue();
    }
}
