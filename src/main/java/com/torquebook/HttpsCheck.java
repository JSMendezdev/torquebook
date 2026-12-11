package com.torquebook;

import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

/**
 * The "https" profile needs a certificate file and its password. Without this check a missing
 * one ends in a long, unclear error from the web server; this stops the start early (before
 * any object is constructed, like DatabasePasswordCheck) and says what to do.
 */
@Configuration
@Profile("https")
public class HttpsCheck {

    @Bean
    static BeanFactoryPostProcessor requireCertificate(Environment env) {
        return beanFactory -> {
            if (env.getProperty("server.ssl.key-store-password", "").isBlank()) {
                throw new IllegalStateException("TORQUEBOOK_KEYSTORE_PASSWORD is not set. HTTPS needs the password"
                        + " of the certificate file: set it in .env, then run ./make-certificate.sh once.");
            }
            String store = env.getProperty("server.ssl.key-store", "");
            // "classpath:" and similar prefixes are Spring's business; only a plain file path is checked here.
            String path = store.startsWith("file:") ? store.substring("file:".length()) : store;
            if (!store.contains(":") || store.startsWith("file:")) {
                if (!Files.isRegularFile(Path.of(path))) {
                    throw new IllegalStateException("The certificate file " + path + " does not exist."
                            + " Run ./make-certificate.sh once to create it.");
                }
            }
        };
    }
}
