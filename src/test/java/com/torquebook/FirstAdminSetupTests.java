package com.torquebook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.DepartmentRepository;
import com.torquebook.domain.Role;
import com.torquebook.org.OrgService;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Step 13: the "local" profile keeps its data in a file, and the first Administrator comes
 * from the environment. Each test starts the whole application itself, on a free port, against
 * a database file in a temporary folder that JUnit deletes afterwards, so nothing here can
 * touch the real data/ folder or the other tests' in-memory database.
 */
class FirstAdminSetupTests {

    private static final String PW = "first-start-temp-9";

    @TempDir Path folder;

    /** Starts the app with the "local" profile on the temporary database file, plus extra settings. */
    private ConfigurableApplicationContext start(String... extra) {
        List<String> args = new ArrayList<>(List.of(
                "--spring.profiles.active=local",
                "--spring.datasource.url=jdbc:h2:file:" + folder.resolve("torquebook-test"),
                "--TORQUEBOOK_DB_PASSWORD=local-test-db-pw",
                "--server.port=0",                      // any free port, so it cannot clash with a running app
                "--spring.main.banner-mode=off"));
        args.addAll(List.of(extra));
        return new SpringApplicationBuilder(TorqueBookApplication.class).run(args.toArray(String[]::new));
    }

    private String[] admin(String username, String password) {
        return new String[] {"--torquebook.setup.admin-username=" + username, "--torquebook.setup.admin-password=" + password};
    }

    @Test
    void theFirstStartCreatesOneBusinessAndOneAdministratorWithATemporaryPassword() {
        try (ConfigurableApplicationContext app = start("--torquebook.setup.admin-username=  Shop.Owner ",
                "--torquebook.setup.admin-password=" + PW, "--torquebook.setup.business-name=  Mendez Auto Test  ")) {
            AppUserRepository users = app.getBean(AppUserRepository.class);
            assertThat(app.getBeanNamesForType(DemoDataSeeder.class)).isEmpty();      // no demo data
            assertThat(users.count()).isEqualTo(1);
            assertThat(app.getBean(BusinessRepository.class).count()).isEqualTo(1);
            AppUser owner = users.findByUsername("shop.owner").orElseThrow();
            assertThat(owner.getRole()).isEqualTo(Role.ADMINISTRATOR);
            assertThat(owner.isEnabled()).isTrue();
            assertThat(owner.isMustChangePassword()).isTrue();
            assertThat(owner.getDepartment()).isNull();
            assertThat(owner.getBusiness().getName()).isEqualTo("Mendez Auto Test");
            assertThat(owner.getPasswordHash()).startsWith("$2").doesNotContain(PW);
            assertThat(app.getBean(PasswordEncoder.class).matches(PW, owner.getPasswordHash())).isTrue();
            assertThat(users.findByUsername("demo.admin")).isEmpty();
        }
    }

    @Test
    void dataSurvivesARestartAndTheSetupIsNotRepeated() {
        Long ownerId;
        try (ConfigurableApplicationContext app = start(admin("shop.owner", PW))) {
            AppUser owner = app.getBean(AppUserRepository.class).findByUsername("shop.owner").orElseThrow();
            ownerId = owner.getId();
            app.getBean(OrgService.class).createDepartment(owner, "Kept After Restart");
        }
        // Second start on the same file, with DIFFERENT setup values: they must be ignored.
        try (ConfigurableApplicationContext app = start(admin("someone.else", "another-temp-pw-1"))) {
            AppUserRepository users = app.getBean(AppUserRepository.class);
            assertThat(users.count()).isEqualTo(1);
            AppUser owner = users.findByUsername("shop.owner").orElseThrow();
            assertThat(owner.getId()).isEqualTo(ownerId);
            assertThat(users.findByUsername("someone.else")).isEmpty();
            assertThat(app.getBean(BusinessRepository.class).count()).isEqualTo(1);
            assertThat(app.getBean(DepartmentRepository.class)
                    .existsByBusinessAndNameKey(owner.getBusiness(), "kept after restart")).isTrue();
        }
        // Third start with no setup values at all: still fine.
        try (ConfigurableApplicationContext app = start()) {
            assertThat(app.getBean(AppUserRepository.class).count()).isEqualTo(1);
        }
    }

    @Test
    void withoutSetupValuesAnEmptyDatabaseStaysEmpty() {
        try (ConfigurableApplicationContext app = start()) {
            assertThat(app.getBean(AppUserRepository.class).count()).isZero();
            assertThat(app.getBean(BusinessRepository.class).count()).isZero();
        }
    }

    @Test
    void aBusinessNameIsOptional() {
        try (ConfigurableApplicationContext app = start(admin("shop.owner", PW))) {
            assertThat(app.getBean(AppUserRepository.class).findByUsername("shop.owner").orElseThrow()
                    .getBusiness().getName()).isEqualTo("My Business");
        }
    }

    @Test
    void badSetupValuesStopTheStartAndCreateNothing() {
        String[][] bad = {
                admin("shop.owner", "short"),                 // password too short
                admin("shop.owner", "x-shop.owner-123"),      // password contains the username
                admin("shop.owner", ""),                      // username without a password
                admin("", PW),                                // password without a username
                admin("no spaces allowed", PW),               // username with odd characters
                admin("ab", PW),                              // username too short
                admin("x".repeat(101), PW),                   // username too long
        };
        for (String[] values : bad) {
            assertThatThrownBy(() -> start(values).close()).as(values[0] + " / " + values[1])
                    .hasRootCauseInstanceOf(RuntimeException.class)
                    .hasStackTraceContaining("Cannot create the first Administrator")
                    .satisfies(e -> assertThat(stackText(e)).doesNotContain(PW));
        }
        assertThatThrownBy(() -> start("--torquebook.setup.admin-username=shop.owner", "--torquebook.setup.admin-password=" + PW,
                "--torquebook.setup.business-name=" + "x".repeat(101)).close())
                .hasStackTraceContaining("Business name must be 100 characters or fewer.");
        try (ConfigurableApplicationContext app = start()) {
            assertThat(app.getBean(AppUserRepository.class).count()).isZero();
            assertThat(app.getBean(BusinessRepository.class).count()).isZero();
        }
    }

    @Test
    void theLocalProfileNeedsADatabasePasswordFromTheEnvironment() {
        assertThatThrownBy(() -> new SpringApplicationBuilder(TorqueBookApplication.class)
                .run("--spring.profiles.active=local", "--spring.main.banner-mode=off", "--server.port=0",
                        "--spring.datasource.url=jdbc:h2:file:" + folder.resolve("no-password")).close())
                .hasStackTraceContaining("TORQUEBOOK_DB_PASSWORD");
    }

    private static String stackText(Throwable e) {
        java.io.StringWriter w = new java.io.StringWriter();
        e.printStackTrace(new java.io.PrintWriter(w));
        return w.toString();
    }
}
