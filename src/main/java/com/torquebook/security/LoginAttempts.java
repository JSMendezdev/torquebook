package com.torquebook.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Basic login rate limiting (security review C1). After MAX_FAILURES wrong passwords for one
 * username within WINDOW, that username is locked for LOCK_TIME. While locked, even the right
 * password is refused, and the page shows the same "Incorrect username or password" message,
 * so the lock does not reveal anything. A successful login clears the count.
 *
 * It counts by the username that was TYPED, whether or not such an account exists, so an
 * attacker cannot tell real usernames apart by when they get locked.
 *
 * The counts live in memory (a map, like a C++ unordered_map from name to a small struct):
 * they are lost on restart and are not shared between several servers. That is enough for
 * one server; see SECURITY_REVIEW.md "TO REVIEW WITH JOEL LATER".
 */
@Component
public class LoginAttempts {

    public static final int MAX_FAILURES = 5;
    public static final Duration WINDOW = Duration.ofMinutes(15);
    public static final Duration LOCK_TIME = Duration.ofMinutes(15);
    /** A cap on how many usernames are tracked, so a flood of made-up names cannot fill memory. */
    static final int MAX_TRACKED = 100_000;

    private static final Logger log = LoggerFactory.getLogger(LoginAttempts.class);

    /** Failures counted since firstFailure; lockedUntil is null unless locked. */
    private record Entry(int failures, Instant firstFailure, Instant lockedUntil) {
        boolean lockedAt(Instant now) {
            return lockedUntil != null && now.isBefore(lockedUntil);
        }

        boolean expiredAt(Instant now) {
            return lockedUntil != null ? !now.isBefore(lockedUntil) : !now.isBefore(firstFailure.plus(WINDOW));
        }
    }

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private final Clock clock;

    public LoginAttempts(Clock clock) {
        this.clock = clock;
    }

    /** Is this username locked right now? Called before the password is even checked. */
    public boolean isLocked(String username) {
        Entry e = entries.get(key(username));
        return e != null && e.lockedAt(clock.instant());
    }

    /** One wrong password (or unknown username). Attempts while locked are not counted. */
    public void recordFailure(String username) {
        String key = key(username);
        Instant now = clock.instant();
        if (!entries.containsKey(key) && entries.size() >= MAX_TRACKED) {
            makeRoom(now);
        }
        boolean[] lockedNow = {false};   // set inside the lambda when this failure starts a lock
        entries.compute(key, (k, e) -> {
            if (e == null || e.expiredAt(now)) {
                return new Entry(1, now, null);                 // a fresh count
            }
            if (e.lockedAt(now)) {
                return e;                                       // already locked: do not extend
            }
            int failures = e.failures() + 1;
            if (failures >= MAX_FAILURES) {
                lockedNow[0] = true;
                return new Entry(failures, e.firstFailure(), now.plus(LOCK_TIME));
            }
            return new Entry(failures, e.firstFailure(), null);
        });
        if (lockedNow[0]) {
            log.warn("Login locked for {} minutes after {} failed attempts for username '{}'",
                    LOCK_TIME.toMinutes(), MAX_FAILURES, printable(key));
        }
    }

    /** A successful login clears the count for that username. */
    public void recordSuccess(String username) {
        entries.remove(key(username));
    }

    /** How many usernames are tracked (for tests). */
    int tracked() {
        return entries.size();
    }

    /** Usernames are compared ignoring case and surrounding spaces, and capped in length. */
    static String key(String username) {
        String k = username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
        return k.length() > 100 ? k.substring(0, 100) : k;
    }

    /** Drop finished entries; if still full, drop the ones that are not locked. Locks are kept. */
    private void makeRoom(Instant now) {
        entries.values().removeIf(e -> e.expiredAt(now));
        if (entries.size() >= MAX_TRACKED) {
            entries.values().removeIf(e -> !e.lockedAt(now));
        }
    }

    /** Typed text goes into the log, so control characters (like line breaks) are removed. */
    private static String printable(String s) {
        return s.replaceAll("\\p{Cntrl}", "?");
    }
}
