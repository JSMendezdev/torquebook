package com.torquebook;

import com.torquebook.domain.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * When the app starts WITHOUT the "dev" profile there are no demo users (security review B1).
 * This says so in the log, so an empty login does not look like a bug.
 */
@Profile("!dev")
@Component
public class NoDemoDataWarning implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(NoDemoDataWarning.class);

    private final AppUserRepository users;

    public NoDemoDataWarning(AppUserRepository users) {
        this.users = users;
    }

    @Override
    public void run(ApplicationArguments args) {
        log.warn("Demo data is OFF: the 'dev' profile is not active, so no demo users were created."
                + " Use ./mvnw spring-boot:run (or --spring.profiles.active=dev) for the local demo."
                + " Accounts in the database: {}", users.count());
    }
}
