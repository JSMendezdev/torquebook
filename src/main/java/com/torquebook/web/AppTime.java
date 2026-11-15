package com.torquebook.web;

import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import org.springframework.stereotype.Component;

/**
 * Shows a stored moment (an Instant, which has no time zone) as a date and time in the
 * installation's one time zone. Templates call it as ${@appTime.format(...)}; the "@" asks
 * Spring for the bean with that name.
 */
@Component("appTime")
public class AppTime {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final Clock clock;

    public AppTime(Clock clock) {
        this.clock = clock;
    }

    public String format(Instant moment) {
        return moment == null ? "" : DATE_TIME.format(moment.atZone(clock.getZone()));
    }

    public String zone() {
        return clock.getZone().getId();
    }
}
