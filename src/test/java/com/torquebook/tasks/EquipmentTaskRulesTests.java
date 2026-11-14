package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.Equipment;
import com.torquebook.domain.EquipmentStatus;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.TaskStatus;
import com.torquebook.equipment.EquipmentHasOpenTasksException;
import com.torquebook.equipment.EquipmentInput;
import com.torquebook.equipment.RetireResult;
import org.junit.jupiter.api.Test;

/**
 * Part 5D: the two equipment rules that had to wait for tasks to exist (deferred from Step 4
 * Parts C2 and C3).
 */
class EquipmentTaskRulesTests extends TaskTestBase {

    private static EquipmentInput same(Equipment e) {
        return new EquipmentInput(e.getName(), e.getEquipmentCode(), e.getManufacturer(), e.getModel(), e.getSerialNumber());
    }

    private Equipment freshEquipment(Equipment e) {
        em.flush();
        em.clear();
        return equipment.findById(e.getId()).orElseThrow();
    }

    // ================= no move while open tasks exist =================

    @Test
    void equipmentWithAnOpenTaskCannotBeMovedAndTheMessageSaysWhy() {
        scheduled(compressor, tc001, 5);
        assertThatThrownBy(() -> service.update(admin, compressor.getId(), bayB.getId(), same(compressor), "ACTIVE"))
                .isInstanceOf(EquipmentHasOpenTasksException.class)
                .hasMessage("This equipment has 1 open maintenance task. Complete or cancel it before moving the equipment to another work center.");
        assertThat(freshEquipment(compressor).getWorkCenter().getName()).isEqualTo("Bay A");
    }

    @Test
    void theMessageCountsEveryOpenTask() {
        scheduled(compressor, tc001, 5);
        scheduled(compressor, tc002, 5);
        assertThatThrownBy(() -> service.update(manager, compressor.getId(), bayB.getId(), same(compressor), "ACTIVE"))
                .isInstanceOf(EquipmentHasOpenTasksException.class)
                .hasMessageContaining("2 open maintenance tasks");
        assertThat(freshEquipment(compressor).getWorkCenter().getName()).isEqualTo("Bay A");
    }

    @Test
    void equipmentWithAnOpenTaskCanStillBeEditedWithoutMoving() {
        scheduled(compressor, tc001, 5);
        service.update(admin, compressor.getId(), bayA.getId(),
                new EquipmentInput("Renamed Compressor", "EQ-001", null, "AC-200", null), "OUT_OF_SERVICE");
        Equipment e = freshEquipment(compressor);
        assertThat(e.getName()).isEqualTo("Renamed Compressor");
        assertThat(e.getStatus()).isEqualTo(EquipmentStatus.OUT_OF_SERVICE);
        assertThat(e.getWorkCenter().getName()).isEqualTo("Bay A");
    }

    @Test
    void equipmentCanMoveOnceItsTasksAreCancelledAndOtherMachinesTasksDoNotBlockIt() {
        MaintenanceTask t = scheduled(compressor, tc001, 5);
        scheduled(pump, tc004, 5);                                   // another machine's open task
        taskService.cancel(admin, t.getId());
        service.update(admin, compressor.getId(), bayB.getId(), same(compressor), "ACTIVE");
        assertThat(freshEquipment(compressor).getWorkCenter().getName()).isEqualTo("Bay B");
    }

    @Test
    void equipmentWithNoTasksMovesFreely() {
        service.update(admin, generator.getId(), bayA.getId(), same(generator), "ACTIVE");
        assertThat(freshEquipment(generator).getWorkCenter().getName()).isEqualTo("Bay A");
    }

    // ================= retiring cancels open tasks =================

    @Test
    void retiringCancelsThatMachinesOpenTasksAndOnlyThose() {
        MaintenanceTask a = scheduled(compressor, tc001, 5);
        MaintenanceTask b = scheduled(compressor, tc002, -2);
        MaintenanceTask alreadyCancelled = scheduled(compressor, tc003, 5);
        taskService.cancel(supervisor, alreadyCancelled.getId());
        MaintenanceTask otherMachine = scheduled(pump, tc004, 5);

        RetireResult result = service.retire(admin, compressor.getId());

        assertThat(result.cancelledTasks()).isEqualTo(2);
        assertThat(freshEquipment(compressor).getStatus()).isEqualTo(EquipmentStatus.RETIRED);
        for (MaintenanceTask t : new MaintenanceTask[] {a, b}) {
            MaintenanceTask after = fresh(t);
            assertThat(after.getStatus()).isEqualTo(TaskStatus.CANCELLED);
            assertThat(after.getCancelReason()).isEqualTo("Equipment retired");
        }
        assertThat(fresh(alreadyCancelled).getCancelReason()).isEqualTo("Cancelled by demo.supervisor");
        assertThat(fresh(otherMachine).isOpen()).isTrue();
    }

    @Test
    void retiringAMachineWithNoTasksCancelsNothing() {
        assertThat(service.retire(admin, generator.getId()).cancelledTasks()).isZero();
        assertThat(freshEquipment(generator).getStatus()).isEqualTo(EquipmentStatus.RETIRED);
    }

    @Test
    void afterRetiringTheCancelledTasksStayReadableAndNoNewTaskCanBeScheduled() {
        MaintenanceTask t = scheduled(compressor, tc001, 5);
        service.retire(admin, compressor.getId());
        assertThat(taskService.requireVisibleTo(admin, t.getId()).getStatus()).isEqualTo(TaskStatus.CANCELLED);
        assertThat(taskService.listVisibleTo(admin, "", TaskFilter.OPEN, 0).getContent()).isEmpty();
        assertThat(taskService.listVisibleTo(admin, "", TaskFilter.CANCELLED, 0).getContent()).hasSize(1);
        assertThatThrownBy(() -> scheduled(compressor, tc001, 5)).isInstanceOf(TaskRuleException.class);
    }
}
