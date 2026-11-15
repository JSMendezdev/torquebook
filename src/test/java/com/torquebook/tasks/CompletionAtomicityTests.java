package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.EquipmentRepository;
import com.torquebook.domain.MaintenanceRecordRepository;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.MaintenanceTaskRepository;
import com.torquebook.domain.TaskCardRepository;
import com.torquebook.domain.TaskStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Part 7A: completion is atomic. This test is deliberately NOT wrapped in a test transaction,
 * so the only transaction is the one CompletionService.complete opens itself. The record is
 * inserted first; then the step that marks the task COMPLETED is made to fail. The insert
 * must be rolled back: no record exists and the task is still OPEN. (A spy changes this
 * test's Spring setup, so it runs with its own in-memory database and cannot disturb other
 * tests.)
 */
@SpringBootTest
class CompletionAtomicityTests {

    @MockitoSpyBean MaintenanceTaskRepository tasks;

    @Autowired CompletionService completion;
    @Autowired MaintenanceTaskService taskService;
    @Autowired MaintenanceRecordRepository records;
    @Autowired AppUserRepository users;
    @Autowired EquipmentRepository equipment;
    @Autowired TaskCardRepository cards;

    @Test
    void ifMarkingTheTaskCompletedFailsNoRecordIsKeptEither() {
        AppUser admin = users.findByUsername("demo.admin").orElseThrow();
        Equipment compressor = equipment.findByBusinessAndCodeKey(admin.getBusiness(), "eq-001").orElseThrow();
        Long cardId = cards.findByBusinessAndCodeKey(admin.getBusiness(), "tc-003").orElseThrow().getId();
        MaintenanceTask task = taskService.schedule(admin, compressor.getId(), cardId,
                taskService.today().plusDays(4).toString());
        long before = records.count();

        doThrow(new IllegalStateException("simulated failure while saving the task"))
                .when(tasks).saveAndFlush(any());

        assertThatThrownBy(() -> completion.complete(admin, task.getId(), "should be rolled back"))
                .isInstanceOf(IllegalStateException.class);

        // Nothing was saved: not the record, not the status change.
        assertThat(records.count()).isEqualTo(before);
        assertThat(records.countByMaintenanceTask(task)).isZero();
        assertThat(tasks.findById(task.getId()).orElseThrow().getStatus()).isEqualTo(TaskStatus.OPEN);
    }
}
