package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.Role;
import com.torquebook.domain.TaskStatus;
import com.torquebook.equipment.EquipmentNotFoundException;
import com.torquebook.org.Paging;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Page;
import org.springframework.security.access.AccessDeniedException;

/** Part 5D: scheduling, cancelling and viewing maintenance tasks, at the service. */
class MaintenanceTaskServiceTests extends TaskTestBase {

    // ================= scheduling: role and scope =================

    @Test
    void administratorSchedulesOnAnyMachineOfOwnBusiness() {
        MaintenanceTask t = taskService.schedule(admin, generator.getId(), tc002.getId(), inDays(10));
        assertThat(t.getStatus()).isEqualTo(TaskStatus.OPEN);
        assertThat(t.getDueDate()).isEqualTo(today.plusDays(10));
        assertThat(t.getEquipment().getEquipmentCode()).isEqualTo("EQ-002");
        assertThat(t.getTaskCard().getCardCode()).isEqualTo("TC-002");
        assertThat(t.getCreatedBy().getUsername()).isEqualTo("demo.admin");
        assertThat(t.getCreatedAt()).isNotNull();
        assertThat(t.getBusiness().getId()).isEqualTo(demo.getId());
    }

    @Test
    void departmentManagerSchedulesOnlyInOwnDepartment() {
        assertThat(taskService.schedule(manager, compressor.getId(), tc001.getId(), inDays(5)).isOpen()).isTrue();
        assertThat(taskService.schedule(manager, pump.getId(), tc004.getId(), inDays(5)).isOpen()).isTrue();
        assertThatThrownBy(() -> taskService.schedule(manager, generator.getId(), tc002.getId(), inDays(5)))
                .isInstanceOf(EquipmentNotFoundException.class);   // another department
        assertThat(tasks.count()).isEqualTo(2);
    }

    @Test
    void supervisorSchedulesOnlyInOwnWorkCenter() {
        assertThat(taskService.schedule(supervisor, compressor.getId(), tc001.getId(), inDays(5)).isOpen()).isTrue();
        assertThatThrownBy(() -> taskService.schedule(supervisor, pump.getId(), tc004.getId(), inDays(5)))
                .isInstanceOf(EquipmentNotFoundException.class);   // sibling work center, same department
        assertThatThrownBy(() -> taskService.schedule(supervisor, generator.getId(), tc002.getId(), inDays(5)))
                .isInstanceOf(EquipmentNotFoundException.class);   // another department
        assertThat(tasks.count()).isEqualTo(1);
    }

    @Test
    void technicianMayNotScheduleEvenInOwnWorkCenter() {
        assertThatThrownBy(() -> taskService.schedule(tech, compressor.getId(), tc001.getId(), inDays(5)))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(tasks.count()).isZero();
    }

    @Test
    void nobodySchedulesOnAnotherBusinesssMachineOrWithAnotherBusinesssCard() {
        for (AppUser caller : new AppUser[] {admin, manager, supervisor}) {
            assertThatThrownBy(() -> taskService.schedule(caller, foreignLathe.getId(), tc001.getId(), inDays(5)))
                    .as("machine, %s", caller.getRole()).isInstanceOf(EquipmentNotFoundException.class);
            assertThatThrownBy(() -> taskService.schedule(caller, compressor.getId(), foreignCard.getId(), inDays(5)))
                    .as("card, %s", caller.getRole()).isInstanceOf(TaskRuleException.class)
                    .hasMessage("Choose a task card from the list.");
        }
        assertThat(tasks.count()).isZero();
    }

    @Test
    void unknownOrMissingIdsAreRefused() {
        assertThatThrownBy(() -> taskService.schedule(admin, 999_999_999L, tc001.getId(), inDays(5)))
                .isInstanceOf(EquipmentNotFoundException.class);
        assertThatThrownBy(() -> taskService.schedule(admin, null, tc001.getId(), inDays(5)))
                .isInstanceOf(EquipmentNotFoundException.class);
        assertThatThrownBy(() -> taskService.schedule(admin, compressor.getId(), 999_999_999L, inDays(5)))
                .isInstanceOf(TaskRuleException.class);
        assertThatThrownBy(() -> taskService.schedule(admin, compressor.getId(), null, inDays(5)))
                .isInstanceOf(TaskRuleException.class);
    }

    @Test
    void usersWithoutTheAssignmentTheirScopeNeedsCannotSchedule() {
        AppUser looseManager = new AppUser(demo, "m2", "h", "M2", Role.DEPARTMENT_MANAGER);
        AppUser looseSupervisor = new AppUser(demo, "s2", "h", "S2", Role.WORK_CENTER_SUPERVISOR);
        for (AppUser caller : new AppUser[] {looseManager, looseSupervisor}) {
            assertThatThrownBy(() -> taskService.schedule(caller, compressor.getId(), tc001.getId(), inDays(5)))
                    .isInstanceOf(EquipmentNotFoundException.class);
        }
    }

    // ================= scheduling: rules =================

    @Test
    void retiredEquipmentCannotGetNewTasksButOutOfServiceEquipmentCan() {
        service.update(admin, pump.getId(), bayB.getId(),
                new com.torquebook.equipment.EquipmentInput("Hydraulic Pump", "EQ-004", null, null, null), "OUT_OF_SERVICE");
        assertThat(taskService.schedule(admin, pump.getId(), tc004.getId(), inDays(5)).isOpen()).isTrue();
        service.retire(admin, compressor.getId());
        assertThatThrownBy(() -> taskService.schedule(admin, compressor.getId(), tc001.getId(), inDays(5)))
                .isInstanceOf(TaskRuleException.class).hasMessage("Retired equipment cannot get new tasks.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "tomorrow", "2026-13-45", "13/11/2026", "2026-11-31"})
    void dueDateMustBeARealDate(String raw) {
        assertThatThrownBy(() -> taskService.schedule(admin, compressor.getId(), tc001.getId(), raw))
                .isInstanceOf(TaskRuleException.class);
        assertThat(tasks.count()).isZero();
    }

    @Test
    void dueDateIsRequiredAndMustBeWithinASensibleRange() {
        Long m = compressor.getId();
        assertThatThrownBy(() -> taskService.schedule(admin, m, tc001.getId(), null))
                .hasMessage("Due date is required.");
        assertThatThrownBy(() -> taskService.schedule(admin, m, tc001.getId(), inDays(-366)))
                .hasMessage("Due date must be within the last year or the next five years.");
        assertThatThrownBy(() -> taskService.schedule(admin, m, tc001.getId(), inDays(5 * 365 + 1)))
                .isInstanceOf(TaskRuleException.class);
        // the edges are allowed, and so are past dates (an overdue job can be entered as overdue)
        assertThat(taskService.schedule(admin, m, tc001.getId(), inDays(-365)).isOverdue(today)).isTrue();
        assertThat(taskService.schedule(admin, m, tc002.getId(), inDays(5 * 365)).isOverdue(today)).isFalse();
        assertThat(taskService.schedule(admin, m, tc003.getId(), " " + inDays(0) + " ").isOverdue(today)).isFalse();
    }

    @Test
    void nothingIsScheduledAutomatically() {
        scheduled(pump, tc004, 3);   // a WEEKLY card
        assertThat(tasks.count()).isEqualTo(1);   // one task, not a series
    }

    // ================= at most one OPEN task per machine and card =================

    @Test
    void aMachineCannotHaveTwoOpenTasksForTheSameCard() {
        scheduled(compressor, tc001, 5);
        assertThatThrownBy(() -> scheduled(compressor, tc001, 9))
                .isInstanceOf(TaskRuleException.class)
                .hasMessage("This machine already has an open task for card TC-001.");
        assertThat(tasks.count()).isEqualTo(1);
    }

    @Test
    void aDifferentCardOrADifferentMachineIsAllowed() {
        scheduled(compressor, tc001, 5);
        scheduled(compressor, tc002, 5);   // same machine, another card
        scheduled(pump, tc001, 5);         // same card, another machine
        assertThat(tasks.count()).isEqualTo(3);
    }

    @Test
    void cancelledAndCompletedTasksDoNotCount() {
        MaintenanceTask first = scheduled(compressor, tc001, 5);
        taskService.cancel(admin, first.getId());
        MaintenanceTask second = scheduled(compressor, tc001, 6);      // allowed: the first is CANCELLED
        // completion arrives in Step 7; mark it completed in the database the way Step 7 will
        em.flush();
        em.createNativeQuery("UPDATE maintenance_task SET status = 'COMPLETED', open_slot = NULL WHERE id = :id")
                .setParameter("id", second.getId()).executeUpdate();
        em.clear();
        MaintenanceTask third = scheduled(compressor, tc001, 7);       // allowed: the second is COMPLETED
        assertThat(third.isOpen()).isTrue();
        assertThat(tasks.count()).isEqualTo(3);
        assertThatThrownBy(() -> scheduled(compressor, tc001, 8)).isInstanceOf(TaskRuleException.class);
    }

    // ================= cancelling =================

    @Test
    void schedulersCancelOpenTasksInTheirScope() {
        MaintenanceTask a = scheduled(compressor, tc001, 5);
        MaintenanceTask b = scheduled(pump, tc004, 5);
        MaintenanceTask c = scheduled(generator, tc002, 5);
        taskService.cancel(supervisor, a.getId());
        taskService.cancel(manager, b.getId());
        taskService.cancel(admin, c.getId());
        MaintenanceTask cancelled = fresh(a);
        assertThat(cancelled.getStatus()).isEqualTo(TaskStatus.CANCELLED);
        assertThat(cancelled.getCancelReason()).isEqualTo("Cancelled by demo.supervisor");
        assertThat(fresh(b).getStatus()).isEqualTo(TaskStatus.CANCELLED);
        assertThat(fresh(c).getStatus()).isEqualTo(TaskStatus.CANCELLED);
    }

    @Test
    void cancellingOutOfScopeOrAnotherBusinesssTaskIsNotFound() {
        MaintenanceTask pumpTask = scheduled(pump, tc004, 5);          // Bay B
        MaintenanceTask generatorTask = scheduled(generator, tc002, 5); // Facilities
        MaintenanceTask foreign = foreignTask();
        assertThatThrownBy(() -> taskService.cancel(supervisor, pumpTask.getId())).isInstanceOf(TaskNotFoundException.class);
        assertThatThrownBy(() -> taskService.cancel(supervisor, generatorTask.getId())).isInstanceOf(TaskNotFoundException.class);
        assertThatThrownBy(() -> taskService.cancel(manager, generatorTask.getId())).isInstanceOf(TaskNotFoundException.class);
        for (AppUser caller : new AppUser[] {admin, manager, supervisor}) {
            assertThatThrownBy(() -> taskService.cancel(caller, foreign.getId())).isInstanceOf(TaskNotFoundException.class);
        }
        assertThatThrownBy(() -> taskService.cancel(admin, 999_999_999L)).isInstanceOf(TaskNotFoundException.class);
        assertThat(fresh(pumpTask).isOpen()).isTrue();
        assertThat(fresh(generatorTask).isOpen()).isTrue();
        assertThat(fresh(foreign).isOpen()).isTrue();
    }

    @Test
    void technicianMayNotCancelAndATaskCannotBeCancelledTwice() {
        MaintenanceTask t = scheduled(compressor, tc001, 5);
        assertThatThrownBy(() -> taskService.cancel(tech, t.getId())).isInstanceOf(AccessDeniedException.class);
        taskService.cancel(admin, t.getId());
        assertThatThrownBy(() -> taskService.cancel(admin, t.getId()))
                .isInstanceOf(TaskRuleException.class).hasMessage("Only an open task can be cancelled.");
    }

    // ================= viewing: one task =================

    @Test
    void aTaskIsVisibleWhereItsMachinesWorkCenterIsVisible() {
        MaintenanceTask bayATask = scheduled(compressor, tc001, 5);
        MaintenanceTask bayBTask = scheduled(pump, tc004, 5);
        MaintenanceTask facilitiesTask = scheduled(generator, tc002, 5);
        MaintenanceTask foreign = foreignTask();

        for (MaintenanceTask t : List.of(bayATask, bayBTask, facilitiesTask)) {
            assertThat(taskService.requireVisibleTo(admin, t.getId()).getId()).isEqualTo(t.getId());
        }
        assertThat(taskService.requireVisibleTo(manager, bayATask.getId())).isNotNull();
        assertThat(taskService.requireVisibleTo(manager, bayBTask.getId())).isNotNull();
        assertThat(taskService.requireVisibleTo(supervisor, bayATask.getId())).isNotNull();

        Object[][] refused = {
            {admin, foreign}, {manager, facilitiesTask}, {manager, foreign},
            {supervisor, bayBTask}, {supervisor, facilitiesTask}, {supervisor, foreign},
            {tech, bayATask}, {tech, bayBTask}, {tech, foreign},
        };
        for (Object[] pair : refused) {
            assertThatThrownBy(() -> taskService.requireVisibleTo((AppUser) pair[0], ((MaintenanceTask) pair[1]).getId()))
                    .isInstanceOf(TaskNotFoundException.class);
        }
        assertThatThrownBy(() -> taskService.requireVisibleTo(admin, null)).isInstanceOf(TaskNotFoundException.class);
    }

    // ================= viewing: lists =================

    private List<String> codes(AppUser user, String q, TaskFilter filter) {
        return taskService.listVisibleTo(user, q, filter, 0).getContent().stream()
                .map(t -> t.getEquipment().getEquipmentCode() + "/" + t.getTaskCard().getCardCode()).toList();
    }

    @Test
    void eachRoleSeesExactlyTheTasksInItsScopeSoonestFirst() {
        scheduled(generator, tc002, 30);   // Facilities
        scheduled(compressor, tc001, 5);   // Bay A
        scheduled(pump, tc004, -3);        // Bay B, overdue
        foreignTask();
        assertThat(codes(admin, "", TaskFilter.OPEN)).containsExactly("EQ-004/TC-004", "EQ-001/TC-001", "EQ-002/TC-002");
        assertThat(codes(manager, "", TaskFilter.OPEN)).containsExactly("EQ-004/TC-004", "EQ-001/TC-001");
        assertThat(codes(supervisor, "", TaskFilter.OPEN)).containsExactly("EQ-001/TC-001");
        assertThat(codes(tech, "", TaskFilter.ALL)).isEmpty();
        assertThat(taskService.seesOnlyAssignedTasks(tech)).isTrue();
        assertThat(taskService.seesOnlyAssignedTasks(supervisor)).isFalse();
        assertThat(codes(foreignAdmin, "", TaskFilter.OPEN)).containsExactly("FX-001/FC-1");
    }

    @Test
    void filtersShowOpenOverdueCancelledOrAll() {
        scheduled(compressor, tc001, 5);
        scheduled(pump, tc004, -3);
        MaintenanceTask cancelled = scheduled(generator, tc002, -20);
        taskService.cancel(admin, cancelled.getId());
        scheduled(fan, tc003, 0);   // due today is not overdue
        assertThat(codes(admin, "", TaskFilter.OPEN)).containsExactly("EQ-004/TC-004", "EQ-003/TC-003", "EQ-001/TC-001");
        assertThat(codes(admin, "", TaskFilter.OVERDUE)).containsExactly("EQ-004/TC-004");
        assertThat(codes(admin, "", TaskFilter.CANCELLED)).containsExactly("EQ-002/TC-002");
        assertThat(codes(admin, "", TaskFilter.COMPLETED)).isEmpty();
        assertThat(codes(admin, "", TaskFilter.ALL)).hasSize(4);
        assertThat(TaskFilter.from("overdue")).isEqualTo(TaskFilter.OVERDUE);
        assertThat(TaskFilter.from("garbage")).isEqualTo(TaskFilter.OPEN);
        assertThat(TaskFilter.from(null)).isEqualTo(TaskFilter.OPEN);
    }

    @Test
    void searchMatchesMachineOrCardAndNeverWidensScope() {
        scheduled(compressor, tc001, 5);
        scheduled(pump, tc004, 5);
        scheduled(generator, tc002, 5);
        foreignTask();
        assertThat(codes(admin, "eq-004", TaskFilter.OPEN)).containsExactly("EQ-004/TC-004");
        assertThat(codes(admin, "GENERATOR", TaskFilter.OPEN)).containsExactly("EQ-002/TC-002");
        assertThat(codes(admin, "tc-001", TaskFilter.OPEN)).containsExactly("EQ-001/TC-001");
        assertThat(codes(admin, "monthly inspection", TaskFilter.OPEN)).containsExactly("EQ-001/TC-001");
        assertThat(codes(admin, "%", TaskFilter.OPEN)).isEmpty();
        assertThat(codes(admin, "foreign", TaskFilter.ALL)).isEmpty();
        assertThat(codes(manager, "generator", TaskFilter.ALL)).isEmpty();
        assertThat(codes(supervisor, "pump", TaskFilter.ALL)).isEmpty();
        assertThat(codes(supervisor, "eq-00", TaskFilter.ALL)).containsExactly("EQ-001/TC-001");
    }

    @Test
    void listsComeBackOnePageAtATimeInsideTheUsersScope() {
        for (int i = 1; i <= 30; i++) {
            Equipment m = add(bayB, "Paging Machine " + i, String.format("PM-%02d", i));
            taskService.schedule(admin, m.getId(), tc004.getId(), inDays(i));
        }
        scheduled(generator, tc002, 1);
        Page<MaintenanceTask> first = taskService.listVisibleTo(manager, "", TaskFilter.OPEN, 0);
        Page<MaintenanceTask> second = taskService.listVisibleTo(manager, "", TaskFilter.OPEN, 1);
        assertThat(first.getTotalElements()).isEqualTo(30);
        assertThat(first.getContent()).hasSize(Paging.PAGE_SIZE);
        assertThat(second.getContent()).hasSize(5);
        assertThat(first.getContent().get(0).getEquipment().getEquipmentCode()).isEqualTo("PM-01");
        assertThat(first.getContent()).allMatch(t -> t.getEquipment().getWorkCenter().getName().equals("Bay B"));
        assertThat(taskService.listVisibleTo(admin, "", TaskFilter.OPEN, 0).getTotalElements()).isEqualTo(31);
        assertThat(taskService.listVisibleTo(supervisor, "", TaskFilter.OPEN, 0).getTotalElements()).isZero();
        assertThat(taskService.listVisibleTo(admin, "", TaskFilter.OPEN, -2).getContent()).hasSize(25);
        assertThat(taskService.listVisibleTo(admin, "", TaskFilter.OPEN, 99).getContent()).isEmpty();
    }
}
