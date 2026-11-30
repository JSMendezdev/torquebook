package com.torquebook;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Security review A2: tenant isolation belongs IN the query. Application code must look a row
 * up by id together with the business (findByIdAndBusiness), never by id alone, so a row of
 * another business can never even be loaded. The JpaRepository methods that ignore the
 * business (findById, getReferenceById, findAll, findAllById, existsById) are therefore not
 * used anywhere in src/main. Tests may still use them to set up or inspect data.
 *
 * This reads the source files, like a very small static-analysis rule.
 */
class TenantQueryGuardTests {

    private static final List<String> FORBIDDEN =
            List.of(".findById(", ".getReferenceById(", ".findAll(", ".findAllById(", ".existsById(", ".getById(");

    @Test
    void applicationCodeNeverLooksUpARowWithoutItsBusiness() throws IOException {
        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                List<String> lines = Files.readAllLines(file);
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    for (String call : FORBIDDEN) {
                        if (line.contains(call)) {
                            offenders.add(file + ":" + (i + 1) + "  " + line.strip());
                        }
                    }
                }
            }
        }
        assertThat(offenders).as("use findByIdAndBusiness instead").isEmpty();
    }
}
