package com.torquebook;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * One clock, in one time zone, for the whole installation (decision 7.8). Code asks this
 * Clock for "today" and "now" instead of calling LocalDate.now() directly, so "today",
 * "overdue" and the times shown on pages mean the same thing everywhere.
 *
 * The zone is the single setting torquebook.time-zone in application.properties: a zone name
 * such as America/Chicago, or the word "system" for the zone of the computer the app runs on.
 */
@Configuration
public class TimeConfig {

    @Bean
    Clock clock(@Value("${torquebook.time-zone:system}") String timeZone) {
        return Clock.system(zoneFor(timeZone));
    }

    /** Turns the setting into a zone. A wrong name stops the app at startup with a clear message. */
    static ZoneId zoneFor(String setting) {
        if (setting == null || setting.isBlank() || setting.strip().equalsIgnoreCase("system")) {
            return ZoneId.systemDefault();
        }
        try {
            return ZoneId.of(setting.strip());
        } catch (DateTimeException e) {
            throw new IllegalStateException("torquebook.time-zone is not a known time zone: '" + setting
                    + "'. Use a name such as America/Chicago, or 'system'.", e);
        }
    }
}
