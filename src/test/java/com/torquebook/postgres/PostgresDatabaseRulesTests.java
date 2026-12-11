package com.torquebook.postgres;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.torquebook.TorqueBookApplication;
import com.torquebook.accounts.UserImportService;
import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Department;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.Frequency;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.TaskCard;
import com.torquebook.domain.WorkCenter;
import com.torquebook.equipment.EquipmentInput;
import com.torquebook.equipment.EquipmentService;
import com.torquebook.org.DuplicateNameException;
import com.torquebook.org.OrgService;
import com.torquebook.tasks.CompletionService;
import com.torquebook.tasks.MaintenanceTaskService;
import com.torquebook.tasks.TaskCardInput;
import com.torquebook.tasks.TaskCardService;
import com.torquebook.tasks.TaskRuleException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * The database's own rules, and the races between two simultaneous requests, on a REAL
 * PostgreSQL. The H2 tests for the same rules read H2's private catalogue and cannot run on
 * PostgreSQL, so this class is their PostgreSQL twin. Skipped where Docker is missing.
 *
 * Why races are tested here as well: "two requests at the same instant" is decided by the
 * database's locking, and that is exactly where two database products may differ.
 */
@Testcontainers(disabledWithoutDocker = true)
class PostgresDatabaseRulesTests {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    static ConfigurableApplicationContext app;
    static JdbcTemplate jdbc;
    static AppUser owner;
    static AppUser supervisor;
    static Department dept;
    static WorkCenter bay;
    static Equipment press;
    static TaskCard card;

    @BeforeAll
    static void startOnPostgres() {
        app = new SpringApplicationBuilder(TorqueBookApplication.class).run(
                "--spring.profiles.active=postgres",
                "--TORQUEBOOK_DB_URL=" + POSTGRES.getJdbcUrl(),
                "--TORQUEBOOK_DB_USERNAME=" + POSTGRES.getUsername(),
                "--TORQUEBOOK_DB_PASSWORD=" + POSTGRES.getPassword(),
                "--torquebook.setup.admin-username=rules.owner",
                "--torquebook.setup.admin-password=rules-first-start-1",
                "--server.port=0", "--spring.main.banner-mode=off");
        jdbc = app.getBean(JdbcTemplate.class);
        AppUserRepository users = app.getBean(AppUserRepository.class);
        owner = users.findByUsername("rules.owner").orElseThrow();
        OrgService org = app.getBean(OrgService.class);
        dept = org.createDepartment(owner, "Rules Department");
        bay = org.createWorkCenter(owner, dept.getId(), "Rules Bay");
        app.getBean(UserImportService.class).importUsers(owner, "rules.super, Rules Supervisor, Supervisor, Rules Bay");
        supervisor = users.findByUsername("rules.super").orElseThrow();
        press = app.getBean(EquipmentService.class)
                .register(owner, bay.getId(), new EquipmentInput("Rules Press", "RP-1", null, null, null));
        card = app.getBean(TaskCardService.class).create(owner, new TaskCardInput("RC-1", "Rules Check", null,
                Frequency.WEEKLY, 10, null, null, null, List.of("Look.", "Sign.")));
    }

    @AfterAll
    static void stop() {
        if (app != null) {
            app.close();
        }
    }

    /** PostgreSQL's error classes, so a row refused for the WRONG reason does not pass the test. */
    private static final String UNIQUE = "23505", CHECK = "23514", NOT_NULL = "23502", FOREIGN_KEY = "23503", TOO_LONG = "22001";

    private static void refused(String sqlState, String what, String sql, Object... args) {
        DataIntegrityViolationException e = catchThrowableOfType(DataIntegrityViolationException.class, () -> jdbc.update(sql, args));
        assertThat(e).as(what).isNotNull();
        assertThat(((java.sql.SQLException) e.getMostSpecificCause()).getSQLState()).as(what).isEqualTo(sqlState);
    }

    @Test
    void everyIndexAndUniqueRuleInTheScriptsExistsInPostgres() throws IOException {
        List<String> expected = new ArrayList<>();
        try (var files = Files.list(Path.of("src/main/resources/db/migration"))) {
            for (Path script : files.filter(p -> p.toString().endsWith(".sql")).toList()) {
                Matcher m = Pattern.compile("create (?:unique )?index (\\w+)|constraint (uk_\\w+) unique",
                        Pattern.CASE_INSENSITIVE).matcher(Files.readString(script));
                while (m.find()) {
                    expected.add((m.group(1) != null ? m.group(1) : m.group(2)).toLowerCase(Locale.ROOT));
                }
            }
        }
        assertThat(expected).as("names found in the scripts").hasSizeGreaterThanOrEqualTo(27);
        List<String> actual = jdbc.queryForList("select indexname from pg_indexes where schemaname = 'public'", String.class);
        assertThat(actual).containsAll(expected);
    }

    @Test
    void businessIdLeadsTheUniqueRulesSoTwoBusinessesCanUseTheSameName() {
        for (String index : List.of("uk_department_business_name", "uk_work_center_business_name",
                "uk_equipment_business_code", "uk_task_card_business_code")) {
            String definition = jdbc.queryForObject("select indexdef from pg_indexes where indexname = ?", String.class, index);
            assertThat(definition).as(index).containsIgnoringCase("unique").contains("(business_id, ");
        }
    }

    @Test
    void postgresItselfRefusesRowsThatBreakTheRules() {
        Long business = owner.getBusiness().getId();
        refused(CHECK, "a name with spaces around it", "insert into department (business_id, name, name_key) values (?, ' x ', 'x')", business);
        refused(CHECK, "an empty name", "insert into department (business_id, name, name_key) values (?, '', 'e')", business);
        refused(NOT_NULL, "a missing name", "insert into department (business_id, name, name_key) values (?, null, 'n')", business);
        refused(TOO_LONG, "a name of 101 characters", "insert into department (business_id, name, name_key) values (?, ?, 'long')",
                business, "x".repeat(101));
        refused(UNIQUE, "a duplicate name key", "insert into department (business_id, name, name_key) values (?, 'Other', ?)",
                business, "rules department");
        refused(NOT_NULL, "a row without a business", "insert into department (business_id, name, name_key) values (null, 'A', 'a')");
        refused(FOREIGN_KEY, "a work center in a department that does not exist",
                "insert into work_center (business_id, department_id, name, name_key) values (?, 999999, 'W', 'w')", business);
        refused(CHECK, "an unknown equipment status", "update equipment set status = 'BROKEN' where id = ?", press.getId());
        refused(CHECK, "an unknown frequency", "update task_card set frequency = 'DAILY' where id = ?", card.getId());
        refused(CHECK, "an unknown role", "update app_user set role = 'WIZARD' where id = ?", supervisor.getId());
        refused(CHECK, "a username with capital letters", "update app_user set username = 'Rules.Super' where id = ?", supervisor.getId());
        refused(UNIQUE, "a duplicate equipment code", "insert into equipment (business_id, work_center_id, status, equipment_code, code_key, name, name_key)"
                + " values (?, ?, 'ACTIVE', 'rp-1', 'rp-1', 'Copy', 'copy')", business, bay.getId());
        refused(CHECK, "a step numbered 0", "insert into task_card_step (task_card_id, step_number, instruction) values (?, 0, 'x')", card.getId());
        refused(UNIQUE, "a second step with the same number",
                "insert into task_card_step (task_card_id, step_number, instruction) values (?, 1, 'again')", card.getId());
        // None of the refused statements left anything behind.
        assertThat(jdbc.queryForObject("select count(*) from department", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from equipment", Integer.class)).isEqualTo(1);
    }

    @Test
    void anOpenTaskMustHoldItsSlotAndAFinishedTaskMustNot() {
        MaintenanceTaskService tasks = app.getBean(MaintenanceTaskService.class);
        MaintenanceTask task = tasks.schedule(owner, press.getId(), card.getId(), tasks.today().plusDays(3).toString());
        try {
            refused(CHECK, "completed but still holding the open slot",
                    "update maintenance_task set status = 'COMPLETED' where id = ?", task.getId());
            refused(CHECK, "open without the slot", "update maintenance_task set open_slot = null where id = ?", task.getId());
            refused(CHECK, "an unknown status", "update maintenance_task set status = 'PAUSED' where id = ?", task.getId());
            refused(CHECK, "assigned to someone, by nobody",
                    "update maintenance_task set assigned_to_user_id = ? where id = ?", supervisor.getId(), task.getId());
            refused(FOREIGN_KEY, "assigned to a user that does not exist",
                    "update maintenance_task set assigned_to_user_id = 999999, assigned_by_user_id = ?, assigned_at = now() where id = ?",
                    owner.getId(), task.getId());
        } finally {
            tasks.cancel(owner, task.getId());
        }
    }

    /** Runs the two attempts at the same instant and returns what each one did. */
    private List<String> race(Callable<String> first, Callable<String> second) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<String>> results = new ArrayList<>();
            for (Callable<String> attempt : List.of(first, second)) {
                results.add(pool.submit(() -> {
                    start.await();
                    return attempt.call();
                }));
            }
            start.countDown();
            List<String> outcome = new ArrayList<>();
            for (Future<String> f : results) {
                outcome.add(f.get(30, TimeUnit.SECONDS));   // any unexpected exception fails the test here
            }
            return outcome;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void twoSignOffsAtTheSameMomentCreateExactlyOneRecordAndOneNextTask() throws Exception {
        MaintenanceTaskService tasks = app.getBean(MaintenanceTaskService.class);
        CompletionService completion = app.getBean(CompletionService.class);
        for (int round = 0; round < 8; round++) {
            MaintenanceTask task = tasks.schedule(owner, press.getId(), card.getId(), tasks.today().plusDays(2).toString());
            List<Callable<String>> attempts = new ArrayList<>();
            for (AppUser who : List.of(owner, supervisor)) {
                attempts.add(() -> {
                    try {
                        completion.complete(who, task.getId(), "by " + who.getUsername());
                        return "ok";
                    } catch (TaskRuleException e) {
                        return "refused";
                    }
                });
            }
            assertThat(race(attempts.get(0), attempts.get(1))).as("round %s", round).containsExactlyInAnyOrder("ok", "refused");
            assertThat(jdbc.queryForObject("select count(*) from maintenance_record where maintenance_task_id = ?",
                    Integer.class, task.getId())).as("round %s", round).isEqualTo(1);
            assertThat(jdbc.queryForObject("select status from maintenance_task where id = ?", String.class, task.getId()))
                    .isEqualTo("COMPLETED");
            assertThat(jdbc.queryForObject("select count(*) from maintenance_task where generated_from_task_id = ?",
                    Integer.class, task.getId())).as("round %s", round).isEqualTo(1);
            // Cancel the automatic next task so the next round can schedule the same card again.
            Long next = jdbc.queryForObject("select id from maintenance_task where generated_from_task_id = ?", Long.class, task.getId());
            tasks.cancel(owner, next);
        }
    }

    @Test
    void twoPeopleSchedulingTheSameWorkAtTheSameMomentCreateOneTask() throws Exception {
        MaintenanceTaskService tasks = app.getBean(MaintenanceTaskService.class);
        String due = tasks.today().plusDays(5).toString();
        for (int round = 0; round < 8; round++) {
            List<Callable<String>> attempts = new ArrayList<>();
            for (AppUser who : List.of(owner, supervisor)) {
                attempts.add(() -> {
                    try {
                        tasks.schedule(who, press.getId(), card.getId(), due);
                        return "ok";
                    } catch (TaskRuleException e) {
                        return "refused";
                    }
                });
            }
            assertThat(race(attempts.get(0), attempts.get(1))).as("round %s", round).containsExactlyInAnyOrder("ok", "refused");
            List<Long> open = jdbc.queryForList(
                    "select id from maintenance_task where equipment_id = ? and status = 'OPEN'", Long.class, press.getId());
            assertThat(open).as("round %s", round).hasSize(1);
            tasks.cancel(owner, open.get(0));
        }
    }

    @Test
    void twoAdministratorsCreatingTheSameDepartmentAtTheSameMomentCreateOne() throws Exception {
        OrgService org = app.getBean(OrgService.class);
        for (int round = 0; round < 8; round++) {
            String name = "Race Department " + round;
            Callable<String> attempt = () -> {
                try {
                    org.createDepartment(owner, name);
                    return "ok";
                } catch (DuplicateNameException e) {
                    return "refused";
                }
            };
            assertThat(race(attempt, attempt)).as("round %s", round).containsExactlyInAnyOrder("ok", "refused");
            assertThat(jdbc.queryForObject("select count(*) from department where name = ?", Integer.class, name)).isEqualTo(1);
            jdbc.update("delete from department where name = ?", name);
        }
    }
}
