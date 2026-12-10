package com.torquebook;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

/**
 * Step 13: the "local" profile keeps real data in a file, so it must not start with an empty
 * database password. The password comes from the environment (TORQUEBOOK_DB_PASSWORD in .env).
 *
 * A BeanFactoryPostProcessor runs after Spring has read the configuration but BEFORE it
 * constructs any object, so this check happens before the database connection is opened and
 * therefore before a database file could be created with no password.
 */
@Configuration
@Profile("local")
public class LocalProfileCheck {

    @Bean
    static BeanFactoryPostProcessor requireDatabasePassword(Environment env) {
        return beanFactory -> {
            if (env.getProperty("spring.datasource.password", "").isBlank()) {
                throw new IllegalStateException("TORQUEBOOK_DB_PASSWORD is not set. The 'local' profile keeps real"
                        + " data, so choose a database password in the .env file (see .env.example) and start"
                        + " with ./run-local.sh.");
            }
        };
    }
}
