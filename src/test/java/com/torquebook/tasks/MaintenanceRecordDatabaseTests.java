package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.MaintenanceRecord;
import com.torquebook.domain.MaintenanceRecordRepository;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.org.ConstraintErrors;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.repository.CrudRepository;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Part 7A: goes around CompletionService and writes straight to the database, to prove the
 * DATABASE enforces the completion-record rules even if the application code is bypassed.
 */
class MaintenanceRecordDatabaseTests extends TaskTestBase {

    @Autowired MaintenanceRecordRepository records;
    @Autowired JdbcTemplate jdbc;

    MaintenanceTask task;

    @BeforeEach
    void oneTask() {
        task = scheduled(compressor, tc001, 5);
    }

    private MaintenanceRecord save(String notes) {
        return records.saveAndFlush(new MaintenanceRecord(task, admin, Instant.now(), notes));
    }

    @Test
    void databaseRefusesASecondRecordForTheSameTask() {
        save("first");
        try {
            save("second");
        } catch (DataIntegrityViolationException e) {
            // ... and the service can tell that it was this rule that failed.
            assertThat(ConstraintErrors.violates(e, MaintenanceRecord.UK_TASK)).isTrue();
            return;
        }
        throw new AssertionError("expected the database to reject a second record for the same task");
    }

    @Test
    void requiredColumnsAreEnforced() {
        Long id = save("ok").getId();
        for (String column : List.of("business_id", "maintenance_task_id", "equipment_id", "work_center_id",
                "task_card_id", "card_code", "card_title", "equipment_code", "equipment_name",
                "completed_by_user_id", "completed_at")) {
            String sql = "UPDATE maintenance_record SET " + column + " = NULL WHERE id = ?";
            assertThatThrownBy(() -> jdbc.update(sql, id)).as(sql).isInstanceOf(DataAccessException.class);
        }
        for (String sql : List.of(
                "UPDATE maintenance_record SET maintenance_task_id = 999999999 WHERE id = ?",   // no such task
                "UPDATE maintenance_record SET completed_by_user_id = 999999999 WHERE id = ?",  // no such person
                "UPDATE maintenance_record SET card_revision = 0 WHERE id = ?",
                "UPDATE maintenance_record SET card_code = '   ' WHERE id = ?",
                "UPDATE maintenance_record SET card_title = '' WHERE id = ?",
                "UPDATE maintenance_record SET equipment_code = ' ' WHERE id = ?",
                "UPDATE maintenance_record SET equipment_name = '' WHERE id = ?")) {
            assertThatThrownBy(() -> jdbc.update(sql, id)).as(sql).isInstanceOf(DataAccessException.class);
        }
    }

    @Test
    void notesRulesAreEnforcedByTheDatabase() {
        Long id = save(null).getId();                                       // no notes is allowed
        String sql = "UPDATE maintenance_record SET notes = ? WHERE id = ?";
        assertThat(jdbc.update(sql, "x".repeat(2000), id)).isEqualTo(1);    // exactly 2000 accepted
        for (String bad : List.of("x".repeat(2001), "", "   ", " padded ")) {
            assertThatThrownBy(() -> jdbc.update(sql, bad, id)).as("notes '%s'", bad.length() > 20 ? "2001 chars" : bad)
                    .isInstanceOf(DataAccessException.class);
        }
    }

    @ParameterizedTest
    @CsvSource({
        "BUSINESS_ID, IDX_RECORD_BUSINESS_COMPLETED",
        "WORK_CENTER_ID, IDX_RECORD_WORK_CENTER_COMPLETED",
        "EQUIPMENT_ID, IDX_RECORD_EQUIPMENT_COMPLETED",
        "COMPLETED_BY_USER_ID, IDX_RECORD_COMPLETED_BY",
        "TASK_CARD_ID, IDX_RECORD_CARD"
    })
    void declaredIndexesExist(String firstColumn, String indexName) {
        List<String> names = jdbc.queryForList(
                "SELECT INDEX_NAME FROM INFORMATION_SCHEMA.INDEX_COLUMNS"
                        + " WHERE TABLE_NAME = 'MAINTENANCE_RECORD' AND COLUMN_NAME = ? AND ORDINAL_POSITION = 1",
                String.class, firstColumn);
        assertThat(names).contains(indexName);
    }

    // ---- "No edits to completion records": there is no code path that could change one ----

    @Test
    void theRepositoryHasNoWayToChangeOrDeleteARecord() {
        assertThat(CrudRepository.class.isAssignableFrom(MaintenanceRecordRepository.class))
                .as("the repository must not inherit delete methods").isFalse();
        assertThat(Arrays.stream(MaintenanceRecordRepository.class.getMethods()).map(Method::getName))
                .noneMatch(n -> n.startsWith("delete") || n.startsWith("remove") || n.startsWith("update"));
    }

    @Test
    void theRecordClassHasNoSetters() {
        assertThat(Arrays.stream(MaintenanceRecord.class.getDeclaredMethods())
                .filter(m -> Modifier.isPublic(m.getModifiers())).map(Method::getName))
                .isNotEmpty().allMatch(n -> n.startsWith("get"));
    }

    @Test
    void hibernateNeverSendsAnUpdateForARecord() throws Exception {
        MaintenanceRecord r = save("original");
        // Force a change the way buggy code might: straight into the private field.
        var field = MaintenanceRecord.class.getDeclaredField("notes");
        field.setAccessible(true);
        field.set(r, "tampered");
        em.flush();
        em.clear();
        assertThat(jdbc.queryForObject("SELECT notes FROM maintenance_record WHERE id = ?", String.class, r.getId()))
                .isEqualTo("original");
    }
}
