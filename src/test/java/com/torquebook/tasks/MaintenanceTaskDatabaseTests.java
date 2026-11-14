package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.MaintenanceTask;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Part 5D: goes around MaintenanceTaskService and writes straight to the database, to prove
 * the DATABASE enforces the task rules even if the application code is bypassed.
 */
class MaintenanceTaskDatabaseTests extends TaskTestBase {

    @Autowired JdbcTemplate jdbc;

    private MaintenanceTask saveOpen(com.torquebook.domain.Equipment machine, com.torquebook.domain.TaskCard card) {
        return tasks.saveAndFlush(new MaintenanceTask(machine, card, today.plusDays(1), admin, Instant.now()));
    }

    @Test
    void databaseRefusesASecondOpenTaskForTheSameMachineAndCard() {
        saveOpen(compressor, tc001);
        assertThatThrownBy(() -> saveOpen(compressor, tc001)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseAllowsADifferentCardOrMachineAndAnyNumberOfFinishedTasks() {
        MaintenanceTask first = saveOpen(compressor, tc001);
        saveOpen(compressor, tc002);
        saveOpen(pump, tc001);
        first.cancel("test");
        tasks.saveAndFlush(first);
        MaintenanceTask second = saveOpen(compressor, tc001);      // slot is free again
        second.cancel("test");
        tasks.saveAndFlush(second);
        saveOpen(compressor, tc001);                                // two CANCELLED + one OPEN
        assertThat(tasks.count()).isEqualTo(5);
    }

    @Test
    void anOpenTaskMustHoldItsSlotAndAFinishedTaskMustNot() {
        Long id = saveOpen(compressor, tc001).getId();
        for (String sql : List.of(
                "UPDATE maintenance_task SET open_slot = NULL WHERE id = ?",                 // OPEN without a slot
                "UPDATE maintenance_task SET status = 'CANCELLED' WHERE id = ?",            // finished but still holding it
                "UPDATE maintenance_task SET status = 'COMPLETED' WHERE id = ?")) {
            assertThatThrownBy(() -> jdbc.update(sql, id)).as(sql).isInstanceOf(DataAccessException.class);
        }
        assertThat(jdbc.update("UPDATE maintenance_task SET status = 'COMPLETED', open_slot = NULL WHERE id = ?", id))
                .isEqualTo(1);
    }

    @Test
    void requiredColumnsAndKnownStatusesAreEnforced() {
        Long id = saveOpen(compressor, tc001).getId();
        for (String sql : List.of(
                "UPDATE maintenance_task SET due_date = NULL WHERE id = ?",
                "UPDATE maintenance_task SET equipment_id = NULL WHERE id = ?",
                "UPDATE maintenance_task SET task_card_id = NULL WHERE id = ?",
                "UPDATE maintenance_task SET business_id = NULL WHERE id = ?",
                "UPDATE maintenance_task SET created_by_user_id = NULL WHERE id = ?",
                "UPDATE maintenance_task SET created_at = NULL WHERE id = ?",
                "UPDATE maintenance_task SET status = NULL WHERE id = ?",
                "UPDATE maintenance_task SET status = 'PAUSED' WHERE id = ?",
                "UPDATE maintenance_task SET equipment_id = 999999999 WHERE id = ?")) {
            assertThatThrownBy(() -> jdbc.update(sql, id)).as(sql).isInstanceOf(DataAccessException.class);
        }
    }

    @Test
    void theServiceRecognisesTheDatabasesDuplicateOpenTaskError() {
        saveOpen(compressor, tc001);
        try {
            saveOpen(compressor, tc001);
        } catch (DataIntegrityViolationException e) {
            assertThat(com.torquebook.org.ConstraintErrors.violates(e, MaintenanceTask.UK_OPEN_SLOT)).isTrue();
            return;
        }
        throw new AssertionError("expected the database to reject the second open task");
    }

    @ParameterizedTest
    @CsvSource({
        "BUSINESS_ID, IDX_TASK_BUSINESS_STATUS_DUE",
        "EQUIPMENT_ID, IDX_TASK_EQUIPMENT",
        "TASK_CARD_ID, IDX_TASK_CARD"
    })
    void declaredIndexesExist(String firstColumn, String indexName) {
        List<String> names = jdbc.queryForList(
                "SELECT INDEX_NAME FROM INFORMATION_SCHEMA.INDEX_COLUMNS"
                        + " WHERE TABLE_NAME = 'MAINTENANCE_TASK' AND COLUMN_NAME = ? AND ORDINAL_POSITION = 1",
                String.class, firstColumn);
        assertThat(names).contains(indexName);
    }

    @Test
    void theDashboardIndexCoversBusinessStatusAndDueDateInThatOrder() {
        List<String> columns = jdbc.queryForList(
                "SELECT COLUMN_NAME FROM INFORMATION_SCHEMA.INDEX_COLUMNS"
                        + " WHERE TABLE_NAME = 'MAINTENANCE_TASK' AND INDEX_NAME = 'IDX_TASK_BUSINESS_STATUS_DUE'"
                        + " ORDER BY ORDINAL_POSITION", String.class);
        assertThat(columns).containsExactly("BUSINESS_ID", "STATUS", "DUE_DATE");
    }
}
