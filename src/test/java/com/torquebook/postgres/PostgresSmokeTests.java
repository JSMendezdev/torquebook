package com.torquebook.postgres;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.torquebook.DemoDataSeeder;
import com.torquebook.TorqueBookApplication;
import com.torquebook.accounts.ImportedUser;
import com.torquebook.accounts.UserImportService;
import com.torquebook.audit.AuditLog;
import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.AuditAction;
import com.torquebook.domain.Department;
import com.torquebook.domain.DepartmentRepository;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.Frequency;
import com.torquebook.domain.MaintenanceRecord;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.TaskCard;
import com.torquebook.domain.WorkCenter;
import com.torquebook.equipment.EquipmentInput;
import com.torquebook.equipment.EquipmentService;
import com.torquebook.equipment.StatusFilter;
import com.torquebook.history.HistoryService;
import com.torquebook.org.ConstraintErrors;
import com.torquebook.org.DuplicateNameException;
import com.torquebook.org.OrgService;
import com.torquebook.tasks.CompletionService;
import com.torquebook.tasks.MaintenanceTaskService;
import com.torquebook.tasks.TaskCardInput;
import com.torquebook.tasks.TaskCardService;
import com.torquebook.tasks.TaskFilter;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * The whole application on a REAL PostgreSQL server. Testcontainers starts PostgreSQL in a
 * Docker container for this class and removes it afterwards. On a computer without Docker
 * the class is skipped (it does not fail), so the ordinary build still works anywhere.
 *
 * Why it exists: every other test runs on H2. This one proves the things that could differ
 * between the two databases: the Flyway scripts run, Hibernate accepts the tables they made,
 * the unique rules and their names behave the same, searching works, and data is still there
 * after a restart.
 */
@Testcontainers(disabledWithoutDocker = true)
class PostgresSmokeTests {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    /** Starts TorqueBook with the "postgres" profile, pointed at the container. */
    private ConfigurableApplicationContext start(String... extra) {
        List<String> args = new ArrayList<>(List.of(
                "--spring.profiles.active=postgres",
                "--TORQUEBOOK_DB_URL=" + POSTGRES.getJdbcUrl(),
                "--TORQUEBOOK_DB_USERNAME=" + POSTGRES.getUsername(),
                "--TORQUEBOOK_DB_PASSWORD=" + POSTGRES.getPassword(),
                "--server.port=0", "--spring.main.banner-mode=off"));
        args.addAll(List.of(extra));
        return new SpringApplicationBuilder(TorqueBookApplication.class).run(args.toArray(String[]::new));
    }

    @Test
    void theWholeWorkflowRunsOnPostgresAndSurvivesARestart() throws java.io.IOException {
        Long recordId;
        try (ConfigurableApplicationContext app = start("--torquebook.setup.admin-username=pg.owner",
                "--torquebook.setup.admin-password=pg-first-start-1", "--torquebook.setup.business-name=Postgres Test Shop")) {
            JdbcTemplate jdbc = app.getBean(JdbcTemplate.class);
            assertThat(jdbc.queryForObject("select version()", String.class)).startsWith("PostgreSQL");
            assertThat(jdbc.queryForObject("select count(*) from flyway_schema_history where success", Integer.class))
                    .isGreaterThanOrEqualTo(1);
            assertThat(app.getBeanNamesForType(DemoDataSeeder.class)).isEmpty();

            AppUserRepository users = app.getBean(AppUserRepository.class);
            AppUser owner = users.findByUsername("pg.owner").orElseThrow();
            OrgService org = app.getBean(OrgService.class);

            // Organization, with the duplicate rules: in code, and in the database itself.
            Department dept = org.createDepartment(owner, "Workshop");
            WorkCenter bay = org.createWorkCenter(owner, dept.getId(), "Bay 1");
            assertThatThrownBy(() -> org.createDepartment(owner, "  WORKSHOP ")).isInstanceOf(DuplicateNameException.class);
            DataIntegrityViolationException refused = catchThrowableOfType(
                    DataIntegrityViolationException.class,
                    () -> app.getBean(DepartmentRepository.class).saveAndFlush(new Department(owner.getBusiness(), "workshop")));
            assertThat(refused).as("PostgreSQL's own unique rule").isNotNull();
            assertThat(ConstraintErrors.violates(refused, Department.UK_NAME)).as("the error names the constraint").isTrue();
            assertThatThrownBy(() -> jdbc.update("insert into department (business_id, name, name_key) values (?, ' padded ', 'padded')",
                    owner.getBusiness().getId())).as("the CHECK that a name is trimmed").isInstanceOf(DataIntegrityViolationException.class);
            org.renameDepartment(owner, dept.getId(), "Main Workshop");

            // People: an import, each with a temporary password.
            List<ImportedUser> people = app.getBean(UserImportService.class).importUsers(owner,
                    "pg.super, Pg Supervisor, Supervisor, Bay 1\npg.tech, Pg Technician, Technician, bay 1");
            assertThat(people).hasSize(2);
            AppUser supervisor = users.findByUsername("pg.super").orElseThrow();
            AppUser tech = users.findByUsername("pg.tech").orElseThrow();

            // Equipment, a task card with steps, a task: scheduled, assigned, moved, completed.
            EquipmentService equipment = app.getBean(EquipmentService.class);
            Equipment press = equipment.register(owner, bay.getId(), new EquipmentInput("Press 100%", "PR_1", null, null, null));
            equipment.register(owner, bay.getId(), new EquipmentInput("Press 100%", "PR-2", null, null, null));   // names may repeat
            assertThatThrownBy(() -> equipment.register(owner, bay.getId(), new EquipmentInput("Other", "pr_1", null, null, null)))
                    .isInstanceOf(DuplicateNameException.class);
            // LIKE wildcards typed by a user are plain text on PostgreSQL too.
            assertThat(equipment.listVisibleTo(owner, "100%", StatusFilter.ALL, 0).getTotalElements()).isEqualTo(2);
            assertThat(equipment.listVisibleTo(owner, "pr_1", StatusFilter.ALL, 0).getTotalElements()).isEqualTo(1);
            assertThat(equipment.listVisibleTo(owner, "%", StatusFilter.ALL, 0).getTotalElements()).isEqualTo(2);
            assertThat(equipment.listVisibleTo(owner, "_", StatusFilter.ALL, 0).getTotalElements()).isEqualTo(1);

            TaskCardService cards = app.getBean(TaskCardService.class);
            TaskCard card = cards.create(owner, new TaskCardInput("PG-1", "Weekly Press Check", null, Frequency.WEEKLY, 15,
                    null, null, "Guard down.", List.of("Stop the press.", "Check the oil.")));
            cards.revise(owner, card.getId(), new TaskCardInput("x", "Weekly Press Check", null, Frequency.WEEKLY, 20,
                    null, null, "Guard down.", List.of("Stop the press.", "Check the oil.", "Sign off.")));
            assertThat(cards.requireRevision(tech, card.getId(), 1).getSteps()).hasSize(2);
            assertThat(cards.requireFor(tech, card.getId()).getSteps()).hasSize(3);

            MaintenanceTaskService tasks = app.getBean(MaintenanceTaskService.class);
            LocalDate today = tasks.today();
            MaintenanceTask task = tasks.schedule(supervisor, press.getId(), card.getId(), today.plusDays(2).toString());
            assertThatThrownBy(() -> tasks.schedule(supervisor, press.getId(), card.getId(), today.plusDays(9).toString()))
                    .as("one open task per machine and card").hasMessageContaining("already has an open task");
            tasks.assign(supervisor, task.getId(), tech.getId());
            tasks.reschedule(supervisor, task.getId(), today.minusDays(1).toString());
            assertThat(tasks.listVisibleTo(supervisor, "", TaskFilter.OVERDUE, 0).getTotalElements()).isEqualTo(1);
            assertThat(tasks.listAssignedTo(tech, "", TaskFilter.OPEN, 0).getTotalElements()).isEqualTo(1);

            CompletionService completion = app.getBean(CompletionService.class);
            MaintenanceRecord record = completion.complete(tech, task.getId(), "Oil topped up.");
            recordId = record.getId();
            assertThat(record.getCardRevision()).isEqualTo(2);
            assertThatThrownBy(() -> completion.complete(tech, task.getId(), "Again.")).as("only one record per task")
                    .isInstanceOf(RuntimeException.class);
            MaintenanceTask next = completion.nextTaskAfter(supervisor, task).orElseThrow();
            assertThat(next.getDueDate()).isEqualTo(today.plusWeeks(1));

            HistoryService history = app.getBean(HistoryService.class);
            assertThat(history.listVisibleTo(tech, "pr_1", "", "", 0).getTotalElements()).isEqualTo(1);
            assertThat(history.listForEquipment(owner, press, "", today.toString(), today.toString(), 0).getTotalElements()).isEqualTo(1);

            // The calculator history (V2) on PostgreSQL: save, list, and clear only one's own.
            com.torquebook.calc.CalcHistoryService calc = app.getBean(com.torquebook.calc.CalcHistoryService.class);
            calc.calculate(tech, "2+3*4", com.torquebook.calc.AngleMode.RADIANS);
            calc.calculate(tech, "sin(30)", com.torquebook.calc.AngleMode.DEGREES);
            calc.calculate(owner, "1+1", com.torquebook.calc.AngleMode.RADIANS);
            assertThat(calc.clear(owner)).isEqualTo(1);
            calc.saveTorque(tech, com.torquebook.calc.TorqueCalculators.convert("100", "FOOT_POUND"));   // V3
            assertThat(calc.history(tech, 0).getTotalElements()).isEqualTo(3);

            AuditLog audit = app.getBean(AuditLog.class);
            assertThat(audit.list(owner, "pg.tech", AuditAction.TASK_COMPLETED, 0).getTotalElements()).isEqualTo(1);
            assertThat(audit.list(owner, "", null, 0).getTotalElements()).isGreaterThanOrEqualTo(12);
        }

        // A second start on the same database, with different first-administrator values.
        try (ConfigurableApplicationContext app = start("--torquebook.setup.admin-username=someone.else",
                "--torquebook.setup.admin-password=another-first-pw-1")) {
            AppUserRepository users = app.getBean(AppUserRepository.class);
            assertThat(users.count()).isEqualTo(3);
            assertThat(users.findByUsername("someone.else")).isEmpty();
            AppUser tech = users.findByUsername("pg.tech").orElseThrow();
            assertThat(tech.getDepartment().getName()).isEqualTo("Main Workshop");
            assertThat(app.getBean(HistoryService.class).listVisibleTo(tech, "", "", "", 0).getContent())
                    .extracting(MaintenanceRecord::getId).containsExactly(recordId);
            // One row per script, however many starts there were. The scripts are counted
            // from the folder, so adding V3, V4... does not break this test (docs/ERRORS.md).
            int scripts;
            try (java.util.stream.Stream<java.nio.file.Path> files =
                         java.nio.file.Files.list(java.nio.file.Path.of("src/main/resources/db/migration"))) {
                scripts = (int) files.filter(f -> f.getFileName().toString().matches("V\\d+__.+\\.sql")).count();
            }
            assertThat(app.getBean(JdbcTemplate.class)
                    .queryForObject("select count(*) from flyway_schema_history", Integer.class))
                    .as("the scripts are not run a second time").isEqualTo(scripts);
            // The calculator history written before the restart is still there.
            assertThat(app.getBean(com.torquebook.calc.CalcHistoryService.class).history(tech, 0).getContent())
                    .extracting(com.torquebook.domain.CalcEntry::getResult).containsExactly("135.6 N·m; 1200.0 in·lb", "0.5", "14");
        }
    }

    @Test
    void thePostgresProfileRefusesToStartWithoutADatabasePassword() {
        assertThatThrownBy(() -> new SpringApplicationBuilder(TorqueBookApplication.class)
                .run("--spring.profiles.active=postgres", "--spring.main.banner-mode=off", "--server.port=0",
                        "--TORQUEBOOK_DB_URL=" + POSTGRES.getJdbcUrl()).close())
                .hasStackTraceContaining("TORQUEBOOK_DB_PASSWORD");
    }
}
