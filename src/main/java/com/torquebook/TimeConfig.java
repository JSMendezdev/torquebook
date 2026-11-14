package com.torquebook;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * One clock for the whole application. Code asks this Clock for "today" instead of calling
 * LocalDate.now() directly, so "today" and "overdue" mean the same everywhere.
 * It uses the server's time zone; a configurable time zone is planned with Step 7.
 */
@Configuration
public class TimeConfig {

    @Bean
    Clock clock() {
        return Clock.systemDefaultZone();
    }
}
