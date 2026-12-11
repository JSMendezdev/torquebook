package com.torquebook;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The database is built by Flyway's numbered scripts, and Hibernate only checks the result.
 * (That check, "validate", is what makes every other test fail if an entity class and the
 * scripts ever disagree: the application would not start.)
 */
@SpringBootTest
class MigrationTests {

    @Autowired JdbcTemplate jdbc;
    @Autowired Environment env;

    @Test
    void flywayBuiltTheTablesAndEveryScriptSucceeded() throws IOException {
        long scripts;
        try (Stream<Path> files = Files.list(Path.of("src/main/resources/db/migration"))) {
            scripts = files.filter(p -> p.getFileName().toString().matches("V\\d+__.+\\.sql")).count();
        }
        assertThat(scripts).isGreaterThanOrEqualTo(1);
        List<Boolean> results = jdbc.queryForList(// Rows without a version are Flyway's own notes (for example "schema created"), not scripts.
                "select \"success\" from \"flyway_schema_history\" where \"version\" is not null", Boolean.class);
        assertThat(results).hasSize((int) scripts).containsOnly(true);
    }

    @Test
    void hibernateOnlyChecksTheTablesAndNeverChangesThem() {
        assertThat(env.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
    }

    @Test
    void noProfileOverridesThatSetting() throws IOException {
        try (Stream<Path> files = Files.list(Path.of("src/main/resources"))) {
            for (Path p : files.filter(f -> f.getFileName().toString().matches("application-.+\\.properties")).toList()) {
                assertThat(Files.readString(p)).as(p.toString()).doesNotContain("ddl-auto");
            }
        }
    }
}
