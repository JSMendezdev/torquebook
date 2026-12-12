package com.torquebook.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * A second login limit, counted per network address (security review 2, finding S1).
 *
 * LoginAttempts locks one USERNAME after 5 wrong passwords. That stops guessing many passwords
 * for one account, but not "password spraying": trying ONE likely password against hundreds of
 * usernames, which never reaches 5 for any of them. This class counts every failed login from
 * one address, whatever username was typed. After the limit, logins from that address are
 * refused until the 15-minute window ends, with the same "Incorrect username or password"
 * message, so the block reveals nothing.
 *
 * A successful login does NOT clear the count: otherwise an attacker who owns one account could
 * reset it between guesses.
 *
 * The address is the one the connection really came from (request.getRemoteAddr()). The
 * "X-Forwarded-For" header is deliberately ignored, because the sender can write anything in it.
 * Consequence: behind a reverse proxy every user shares the proxy's address; raise the limit
 * there (torquebook.login.max-failures-per-address) or count at the proxy instead.
 *
 * Like LoginAttempts, the counts live in memory: one server only, and lost on restart.
 */
@Component
public class LoginAddressLimit {

    public static final Duration WINDOW = Duration.ofMinutes(15);
    /** A cap on how many addresses are tracked, so a flood cannot fill memory. */
    static final int MAX_TRACKED = 100_000;

    private static final Logger log = LoggerFactory.getLogger(LoginAddressLimit.class);

    private record Entry(int failures, Instant windowStart) {
        boolean expiredAt(Instant now) {
            return !now.isBefore(windowStart.plus(WINDOW));
        }
    }

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private final Clock clock;
    private final int maxFailures;

    public LoginAddressLimit(Clock clock,
                             @Value("${torquebook.login.max-failures-per-address:50}") int maxFailures) {
        if (maxFailures < 1) {
            throw new IllegalStateException("torquebook.login.max-failures-per-address must be 1 or more.");
        }
        this.clock = clock;
        this.maxFailures = maxFailures;
    }

    /** Has this address used up its failed logins for the current window? */
    public boolean isBlocked(String address) {
        Entry e = entries.get(key(address));
        return e != null && !e.expiredAt(clock.instant()) && e.failures() >= maxFailures;
    }

    /** One failed login from this address, whatever the reason and whatever the username. */
    public void recordFailure(String address) {
        String key = key(address);
        Instant now = clock.instant();
        if (!entries.containsKey(key) && entries.size() >= MAX_TRACKED) {
            entries.values().removeIf(e -> e.expiredAt(now));
            if (entries.size() >= MAX_TRACKED) {
                return; // full of live entries: stop adding rather than grow without limit
            }
        }
        Entry after = entries.compute(key, (k, e) ->
                e == null || e.expiredAt(now) ? new Entry(1, now) : new Entry(e.failures() + 1, e.windowStart()));
        if (after.failures() == maxFailures) {
            // The address comes from the connection, not from typed text, so it is safe to log.
            log.warn("Logins from address {} are refused for up to {} minutes after {} failed attempts",
                    key, WINDOW.toMinutes(), maxFailures);
        }
    }

    int tracked() {
        return entries.size();
    }

    private static String key(String address) {
        return address == null ? "" : address;
    }
}
