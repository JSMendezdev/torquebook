package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.EquipmentRepository;
import com.torquebook.domain.EquipmentStatus;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.MaintenanceTaskRepository;
import com.torquebook.domain.TaskCardRepository;
import com.torquebook.domain.TaskStatus;
import com.torquebook.equipment.EquipmentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Part 5D: retirement is atomic. This test is deliberately NOT wrapped in a test transaction,
 * so the only transaction is the one EquipmentService.retire opens itself. The step that
 * cancels the open tasks is made to fail; the status change that happened just before it, in
 * the same transaction, must be rolled back: the machine is still Active and its task is
 * still Open. (A spy changes this test's Spring setup, so it runs with its own in-memory
 * database and cannot disturb other tests.)
 */
@SpringBootTest
class RetireAtomicityTests {

    @MockitoSpyBean OpenTasks openTasks;

    @Autowired EquipmentService equipmentService;
    @Autowired MaintenanceTaskService taskService;
    @Autowired AppUserRepository users;
    @Autowired EquipmentRepository equipment;
    @Autowired TaskCardRepository cards;
    @Autowired MaintenanceTaskRepository tasks;

    @Test
    void ifCancellingTheTasksFailsTheMachineIsNotRetiredEither() {
        AppUser admin = users.findByUsername("demo.admin").orElseThrow();
        Equipment fan = equipment.findByBusinessAndCodeKey(admin.getBusiness(), "eq-003").orElseThrow();
        Long cardId = cards.findByBusinessAndCodeKey(admin.getBusiness(), "tc-003").orElseThrow().getId();
        tasks.findAll().stream().filter(t -> t.getEquipment().getId().equals(fan.getId()) && t.isOpen())
                .forEach(t -> taskService.cancel(admin, t.getId()));   // start from a known state
        MaintenanceTask task = taskService.schedule(admin, fan.getId(), cardId, taskService.today().plusDays(4).toString());

        doThrow(new IllegalStateException("simulated failure while cancelling tasks"))
                .when(openTasks).cancelAllFor(any(), any());

        assertThatThrownBy(() -> equipmentService.retire(admin, fan.getId()))
                .isInstanceOf(IllegalStateException.class);

        // Nothing was saved: not the retirement, not a cancellation.
        assertThat(equipment.findById(fan.getId()).orElseThrow().getStatus()).isEqualTo(EquipmentStatus.ACTIVE);
        assertThat(tasks.findById(task.getId()).orElseThrow().getStatus()).isEqualTo(TaskStatus.OPEN);
    }
}
