package com.torquebook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Role;
import com.torquebook.tasks.MaintenanceTaskService;
import com.torquebook.tasks.TaskFilter;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * The extra demo scenarios (collision shop, telecom operator). Each test starts the real
 * application with the scenario chosen, on its own empty in-memory database, and checks what
 * was built. The default scenario is covered by every other test in the suite.
 */
class DemoScenarioTests {

    private static ConfigurableApplicationContext start(String scenario) {
        return new SpringApplicationBuilder(TorqueBookApplication.class).run(
                "--spring.profiles.active=dev", "--torquebook.demo.scenario=" + scenario,
                "--server.port=0", "--spring.main.banner-mode=off");
    }

    @ParameterizedTest
    @ValueSource(strings = {"collision", "telecom"})
    void aScenarioBuildsACompleteBusinessWithTheUsualDemoPeople(String scenario) {
        try (ConfigurableApplicationContext app = start(scenario)) {
            JdbcTemplate jdbc = app.getBean(JdbcTemplate.class);
            DemoScenarios.Scenario data = DemoScenarios.find(scenario);

            assertThat(app.getBean(BusinessRepository.class).findAll()).singleElement()
                    .satisfies(b -> assertThat(b.getName()).isEqualTo(data.businessName()).startsWith("Demo "));
            assertThat(count(jdbc, "department")).isEqualTo(data.departments().size());
            assertThat(count(jdbc, "work_center")).isEqualTo(3);
            assertThat(count(jdbc, "equipment")).isEqualTo(data.machines().size()).isEqualTo(6);
            assertThat(count(jdbc, "task_card")).isEqualTo(data.cards().size()).isEqualTo(6);
            // One completed task with its record, and the next one scheduled automatically.
            assertThat(count(jdbc, "maintenance_record")).isEqualTo(1);
            assertThat(count(jdbc, "maintenance_task")).isEqualTo(data.tasks().size() + 2);

            // The same six people as the default demo, with the same published demo passwords.
            AppUserRepository users = app.getBean(AppUserRepository.class);
            PasswordEncoder encoder = app.getBean(PasswordEncoder.class);
            assertThat(users.count()).isEqualTo(6);
            AppUser tech = users.findByUsername("demo.tech").orElseThrow();
            AppUser supervisor = users.findByUsername("demo.supervisor").orElseThrow();
            assertThat(encoder.matches("demo-only-tech-pw", tech.getPasswordHash())).isTrue();
            assertThat(tech.getRole()).isEqualTo(Role.TECHNICIAN);
            assertThat(tech.getWorkCenter().getId()).isEqualTo(supervisor.getWorkCenter().getId());
            assertThat(users.findByUsername("demo.admin").orElseThrow().getRole()).isEqualTo(Role.ADMINISTRATOR);

            // Every work center has a Technician, so every seeded task can be assigned to somebody.
            assertThat(jdbc.queryForObject("select count(*) from work_center w where not exists"
                    + " (select 1 from app_user u where u.work_center_id = w.id and u.role = 'TECHNICIAN')",
                    Integer.class)).isZero();

            // There is overdue work and upcoming work to show, whatever day the demo is started.
            MaintenanceTaskService tasks = app.getBean(MaintenanceTaskService.class);
            AppUser admin = users.findByUsername("demo.admin").orElseThrow();
            assertThat(tasks.listVisibleTo(admin, "", TaskFilter.OVERDUE, 0).getTotalElements()).isEqualTo(2);
            assertThat(tasks.listVisibleTo(admin, "", TaskFilter.OPEN, 0).getTotalElements())
                    .isEqualTo(data.tasks().size() + 1);
        }
    }

    @Test
    void everyScenarioUsesOnlyFictionalNamesAndItsOwnCodes() {
        for (String key : List.of("collision", "telecom")) {
            DemoScenarios.Scenario s = DemoScenarios.find(key);
            assertThat(s.key()).isEqualTo(key);
            assertThat(s.businessName()).startsWith("Demo ");
            assertThat(s.machines()).allSatisfy(m -> assertThat(m.serial()).startsWith("DEMO-SN-"));
            assertThat(s.machines().stream().map(DemoScenarios.Machine::code)).doesNotHaveDuplicates();
            assertThat(s.cards().stream().map(c -> c.cardCode())).doesNotHaveDuplicates();
            // Every task and completed job names a machine and a card that the scenario defines.
            List<String> machines = s.machines().stream().map(DemoScenarios.Machine::code).toList();
            List<String> cards = s.cards().stream().map(c -> c.cardCode()).toList();
            assertThat(s.tasks()).allSatisfy(t -> {
                assertThat(machines).contains(t.machineCode());
                assertThat(cards).contains(t.cardCode());
            });
            assertThat(s.completed()).allSatisfy(d -> {
                assertThat(machines).contains(d.machineCode());
                assertThat(cards).contains(d.cardCode());
            });
        }
        assertThat(DemoScenarios.find(DemoScenarios.DEFAULT)).isNull();   // built in DemoDataSeeder
    }

    @Test
    void anUnknownScenarioStopsTheStartWithAClearMessage() {
        assertThatThrownBy(() -> start("colision").close())
                .hasStackTraceContaining("Unknown torquebook.demo.scenario 'colision'")
                .hasStackTraceContaining("auto-shop, collision, telecom");
    }

    private static int count(JdbcTemplate jdbc, String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }
}
