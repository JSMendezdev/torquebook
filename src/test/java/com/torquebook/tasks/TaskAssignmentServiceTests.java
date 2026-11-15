package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.Option;
import com.torquebook.domain.Role;
import com.torquebook.domain.TaskStatus;
import com.torquebook.org.OrgScope;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Page;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;

/**
 * Part 6A: assignment rules at the service.
 *
 * Tasks: bayATask (compressor, Bay A), bayBTask (pump, Bay B), facilitiesTask (generator,
 * Building Systems), foreign (another business).
 * People: supervisor and tech are in Bay A (seeded). Added here: techA2 (Bay A), techB and
 * supB (Bay B), techF (Building Systems), disabledTech (Bay A, disabled), foreignTech
 * (another business).
 */
class TaskAssignmentServiceTests extends TaskTestBase {

    @Autowired OrgScope scope;
    @Autowired JdbcTemplate jdbc;

    MaintenanceTask bayATask, bayBTask, facilitiesTask, foreign;
    AppUser techA2, techB, supB, techF, disabledTech, foreignTech;

    @BeforeEach
    void tasksAndPeople() {
        bayATask = scheduled(compressor, tc001, 5);
        bayBTask = scheduled(pump, tc004, -3);
        facilitiesTask = scheduled(generator, tc002, 30);
        foreign = foreignTask();
        techA2 = person("tech.a2", Role.TECHNICIAN, bayA);
        techB = person("tech.b", Role.TECHNICIAN, bayB);
        supB = person("sup.b", Role.WORK_CENTER_SUPERVISOR, bayB);
        techF = person("tech.f", Role.TECHNICIAN, building);
        disabledTech = person("tech.off", Role.TECHNICIAN, bayA);
        em.flush();
        em.createNativeQuery("UPDATE app_user SET enabled = FALSE WHERE id = :id")
                .setParameter("id", disabledTech.getId()).executeUpdate();
        em.clear();
        disabledTech = users.findById(disabledTech.getId()).orElseThrow();
        foreignTech = users.save(new AppUser(otherBusiness, "foreign.tech", "h", "Foreign Tech", Role.TECHNICIAN,
                foreignWc.getDepartment(), foreignWc));
    }

    private AppUser person(String username, Role role, com.torquebook.domain.WorkCenter wc) {
        return users.save(new AppUser(demo, username, "h", "Person " + username, role, wc.getDepartment(), wc));
    }

    // ================= who may assign, and where =================

    @Test
    void administratorAssignsAnyTaskOfOwnBusiness() {
        MaintenanceTask t = taskService.assign(admin, bayATask.getId(), tech.getId());
        assertThat(t.getAssignedTo().getUsername()).isEqualTo("demo.tech");
        assertThat(t.getAssignedBy().getUsername()).isEqualTo("demo.admin");
        assertThat(t.getAssignedAt()).isNotNull();
        assertThat(taskService.assign(admin, facilitiesTask.getId(), techF.getId()).isAssignedTo(techF)).isTrue();
    }

    @Test
    void departmentManagerAssignsOnlyInOwnDepartment() {
        assertThat(taskService.assign(manager, bayATask.getId(), tech.getId()).isAssignedTo(tech)).isTrue();
        assertThat(taskService.assign(manager, bayBTask.getId(), techB.getId()).isAssignedTo(techB)).isTrue();
        assertThatThrownBy(() -> taskService.assign(manager, facilitiesTask.getId(), techF.getId()))
                .isInstanceOf(TaskNotFoundException.class);                 // another department's task
        assertThat(fresh(facilitiesTask).getAssignedTo()).isNull();
    }

    @Test
    void supervisorAssignsOnlyInOwnWorkCenterAndMayAssignToThemselves() {
        assertThat(taskService.assign(supervisor, bayATask.getId(), tech.getId()).isAssignedTo(tech)).isTrue();
        assertThat(taskService.assign(supervisor, bayATask.getId(), supervisor.getId()).isAssignedTo(supervisor)).isTrue();
        assertThatThrownBy(() -> taskService.assign(supervisor, bayBTask.getId(), techB.getId()))
                .isInstanceOf(TaskNotFoundException.class);                 // sibling work center
        assertThatThrownBy(() -> taskService.assign(supervisor, facilitiesTask.getId(), techF.getId()))
                .isInstanceOf(TaskNotFoundException.class);                 // another department
        assertThat(fresh(bayBTask).getAssignedTo()).isNull();
    }

    @Test
    void technicianMayNotAssignOrUnassign() {
        assertThatThrownBy(() -> taskService.assign(tech, bayATask.getId(), tech.getId()))
                .isInstanceOf(AccessDeniedException.class);
        taskService.assign(admin, bayATask.getId(), tech.getId());
        assertThatThrownBy(() -> taskService.unassign(tech, bayATask.getId())).isInstanceOf(AccessDeniedException.class);
        assertThat(fresh(bayATask).isAssignedTo(tech)).isTrue();
    }

    @Test
    void nobodyAssignsAnotherBusinesssTask() {
        for (AppUser caller : new AppUser[] {admin, manager, supervisor}) {
            assertThatThrownBy(() -> taskService.assign(caller, foreign.getId(), tech.getId()))
                    .isInstanceOf(TaskNotFoundException.class);
            assertThatThrownBy(() -> taskService.unassign(caller, foreign.getId()))
                    .isInstanceOf(TaskNotFoundException.class);
        }
        assertThatThrownBy(() -> taskService.assign(admin, 999_999_999L, tech.getId())).isInstanceOf(TaskNotFoundException.class);
        assertThat(fresh(foreign).getAssignedTo()).isNull();
    }

    // ================= who may be assigned =================

    @Test
    void assigneeFromAnotherBusinessOrUnknownIsNotFound() {
        for (AppUser caller : new AppUser[] {admin, manager, supervisor}) {
            assertThatThrownBy(() -> taskService.assign(caller, bayATask.getId(), foreignTech.getId()))
                    .as("foreign, %s", caller.getRole()).isInstanceOf(AssigneeNotFoundException.class);
            assertThatThrownBy(() -> taskService.assign(caller, bayATask.getId(), 999_999_999L))
                    .isInstanceOf(AssigneeNotFoundException.class);
            assertThatThrownBy(() -> taskService.assign(caller, bayATask.getId(), null))
                    .isInstanceOf(AssigneeNotFoundException.class);
        }
        assertThat(fresh(bayATask).getAssignedTo()).isNull();
    }

    @Test
    void assigneeOutsideTheCallersScopeIsNotFound() {
        // a Supervisor of Bay A cannot even name a person of Bay B; a manager cannot name one of Facilities
        assertThatThrownBy(() -> taskService.assign(supervisor, bayATask.getId(), techB.getId()))
                .isInstanceOf(AssigneeNotFoundException.class);
        assertThatThrownBy(() -> taskService.assign(manager, bayATask.getId(), techF.getId()))
                .isInstanceOf(AssigneeNotFoundException.class);
        assertThat(fresh(bayATask).getAssignedTo()).isNull();
    }

    @Test
    void assigneeMustBelongToTheMachinesWorkCenter() {
        // these callers may see the person, but the person is not in the machine's work center
        assertThatThrownBy(() -> taskService.assign(admin, bayATask.getId(), techB.getId()))
                .isInstanceOf(TaskRuleException.class).hasMessageStartingWith("Choose a person from the list");
        assertThatThrownBy(() -> taskService.assign(manager, bayATask.getId(), techB.getId()))
                .isInstanceOf(TaskRuleException.class);
        assertThatThrownBy(() -> taskService.assign(admin, bayATask.getId(), techF.getId()))
                .isInstanceOf(TaskRuleException.class);
        assertThat(fresh(bayATask).getAssignedTo()).isNull();
    }

    @Test
    void onlyTechniciansAndSupervisorsCanBeGivenATask() {
        assertThatThrownBy(() -> taskService.assign(admin, bayATask.getId(), manager.getId()))
                .isInstanceOf(TaskRuleException.class);
        assertThatThrownBy(() -> taskService.assign(admin, bayATask.getId(), admin.getId()))
                .isInstanceOf(TaskRuleException.class);
        assertThatThrownBy(() -> taskService.assign(manager, bayATask.getId(), manager.getId()))
                .isInstanceOf(TaskRuleException.class);
        assertThat(taskService.assign(admin, bayBTask.getId(), supB.getId()).isAssignedTo(supB)).isTrue();
    }

    @Test
    void aDisabledPersonCannotBeGivenATask() {
        assertThatThrownBy(() -> taskService.assign(admin, bayATask.getId(), disabledTech.getId()))
                .isInstanceOf(TaskRuleException.class);
        assertThat(fresh(bayATask).getAssignedTo()).isNull();
    }

    @Test
    void theDropdownOffersOnlyEligiblePeople() {
        assertThat(taskService.assigneeOptionsFor(admin, bayATask)).extracting(Option::name)
                .containsExactly("Person tech.a2", "Sam Supervisor", "Taylor Technician");
        assertThat(taskService.assigneeOptionsFor(manager, bayBTask)).extracting(Option::name)
                .containsExactly("Person sup.b", "Person tech.b", "Riley Technician");   // Riley is the seeded Bay B Technician
        assertThat(taskService.assigneeOptionsFor(tech, bayATask)).isEmpty();
    }

    // ================= one assignee, open tasks only =================

    @Test
    void reassigningReplacesTheAssigneeAndUnassigningClearsIt() {
        taskService.assign(supervisor, bayATask.getId(), tech.getId());
        taskService.assign(manager, bayATask.getId(), techA2.getId());
        MaintenanceTask t = fresh(bayATask);
        assertThat(t.isAssignedTo(techA2)).isTrue();
        assertThat(t.isAssignedTo(tech)).isFalse();
        assertThat(t.getAssignedBy().getUsername()).isEqualTo("demo.manager");
        taskService.unassign(supervisor, bayATask.getId());
        t = fresh(bayATask);
        assertThat(t.getAssignedTo()).isNull();
        assertThat(t.getAssignedBy()).isNull();
        assertThat(t.getAssignedAt()).isNull();
        assertThat(t.isOpen()).isTrue();
    }

    @Test
    void cancelledAndCompletedTasksCannotBeAssignedOrUnassigned() {
        taskService.assign(admin, bayATask.getId(), tech.getId());
        taskService.cancel(admin, bayATask.getId());
        assertThatThrownBy(() -> taskService.assign(admin, bayATask.getId(), techA2.getId()))
                .isInstanceOf(TaskRuleException.class).hasMessage("Only an open task can be assigned.");
        assertThatThrownBy(() -> taskService.unassign(admin, bayATask.getId()))
                .isInstanceOf(TaskRuleException.class).hasMessage("Only an open task can be unassigned.");
        assertThat(fresh(bayATask).isAssignedTo(tech)).isTrue();   // the record of who had it is kept

        em.createNativeQuery("UPDATE maintenance_task SET status = 'COMPLETED', open_slot = NULL WHERE id = :id")
                .setParameter("id", bayBTask.getId()).executeUpdate();
        em.clear();
        assertThatThrownBy(() -> taskService.assign(admin, bayBTask.getId(), techB.getId()))
                .isInstanceOf(TaskRuleException.class).hasMessage("Only an open task can be assigned.");
    }

    @Test
    void retiringAMachineCancelsItsAssignedTasksToo() {
        taskService.assign(admin, bayATask.getId(), tech.getId());
        service.retire(admin, compressor.getId());
        MaintenanceTask t = fresh(bayATask);
        assertThat(t.getStatus()).isEqualTo(TaskStatus.CANCELLED);
        assertThat(t.isAssignedTo(tech)).isTrue();
    }

    // ================= "my tasks" =================

    private List<String> mine(AppUser user, String q, TaskFilter filter) {
        return taskService.listAssignedTo(user, q, filter, 0).getContent().stream()
                .map(t -> t.getEquipment().getEquipmentCode() + "/" + t.getTaskCard().getCardCode()).toList();
    }

    @Test
    void myTasksShowsOnlyTheCallersOwnAssignedTasks() {
        MaintenanceTask second = scheduled(compressor, tc002, -4);
        taskService.assign(admin, bayATask.getId(), tech.getId());
        taskService.assign(admin, second.getId(), tech.getId());
        taskService.assign(admin, bayBTask.getId(), techB.getId());
        assertThat(mine(tech, "", TaskFilter.OPEN)).containsExactly("EQ-001/TC-002", "EQ-001/TC-001");
        assertThat(mine(tech, "", TaskFilter.OVERDUE)).containsExactly("EQ-001/TC-002");
        assertThat(mine(tech, "tc-001", TaskFilter.OPEN)).containsExactly("EQ-001/TC-001");
        assertThat(mine(tech, "pump", TaskFilter.ALL)).isEmpty();          // techB's task
        assertThat(mine(techB, "", TaskFilter.OPEN)).containsExactly("EQ-004/TC-004");
        assertThat(mine(techA2, "", TaskFilter.ALL)).isEmpty();
        assertThat(mine(supervisor, "", TaskFilter.ALL)).isEmpty();       // sees Bay A tasks, but none is "mine"
        assertThat(mine(foreignTech, "", TaskFilter.ALL)).isEmpty();
        taskService.cancel(admin, second.getId());
        assertThat(mine(tech, "", TaskFilter.OPEN)).containsExactly("EQ-001/TC-001");
        assertThat(mine(tech, "", TaskFilter.CANCELLED)).containsExactly("EQ-001/TC-002");
    }

    @Test
    void myTasksIsPaged() {
        for (int i = 1; i <= 30; i++) {
            Equipment m = add(bayA, "Paging Machine " + i, String.format("PM-%02d", i));
            MaintenanceTask t = taskService.schedule(admin, m.getId(), tc001.getId(), inDays(i));
            taskService.assign(supervisor, t.getId(), i <= 28 ? tech.getId() : techA2.getId());
        }
        Page<MaintenanceTask> first = taskService.listAssignedTo(tech, "", TaskFilter.OPEN, 0);
        assertThat(first.getTotalElements()).isEqualTo(28);
        assertThat(first.getContent()).hasSize(25).allMatch(t -> t.isAssignedTo(tech));
        assertThat(taskService.listAssignedTo(tech, "", TaskFilter.OPEN, 1).getContent()).hasSize(3);
        assertThat(taskService.listAssignedTo(techA2, "", TaskFilter.OPEN, 0).getTotalElements()).isEqualTo(2);
    }

    // ================= scope helper and database =================

    @Test
    void canAccessUserFollowsThePeopleListRules() {
        assertThat(scope.canAccessUser(admin, techF)).isTrue();
        assertThat(scope.canAccessUser(admin, foreignTech)).isFalse();
        assertThat(scope.canAccessUser(manager, techB)).isTrue();
        assertThat(scope.canAccessUser(manager, techF)).isFalse();
        assertThat(scope.canAccessUser(manager, admin)).isFalse();        // no department
        assertThat(scope.canAccessUser(supervisor, tech)).isTrue();
        assertThat(scope.canAccessUser(supervisor, techB)).isFalse();
        assertThat(scope.canAccessUser(tech, supervisor)).isFalse();
        assertThat(scope.canAccessUser(admin, null)).isFalse();
    }

    @Test
    void databaseKeepsTheThreeAssignmentColumnsTogetherAndChecksTheUserExists() {
        Long id = bayATask.getId();
        em.flush();
        for (String sql : List.of(
                "UPDATE maintenance_task SET assigned_to_user_id = " + tech.getId() + " WHERE id = ?",
                "UPDATE maintenance_task SET assigned_at = CURRENT_TIMESTAMP WHERE id = ?",
                "UPDATE maintenance_task SET assigned_to_user_id = 999999999, assigned_by_user_id = " + admin.getId()
                        + ", assigned_at = CURRENT_TIMESTAMP WHERE id = ?")) {
            assertThatThrownBy(() -> jdbc.update(sql, id)).as(sql).isInstanceOf(DataAccessException.class);
        }
        assertThat(jdbc.update("UPDATE maintenance_task SET assigned_to_user_id = " + tech.getId()
                + ", assigned_by_user_id = " + admin.getId() + ", assigned_at = CURRENT_TIMESTAMP WHERE id = ?", id)).isEqualTo(1);
    }

    @Test
    void theMyTasksIndexExists() {
        List<String> columns = jdbc.queryForList(
                "SELECT COLUMN_NAME FROM INFORMATION_SCHEMA.INDEX_COLUMNS"
                        + " WHERE TABLE_NAME = 'MAINTENANCE_TASK' AND INDEX_NAME = 'IDX_TASK_ASSIGNEE'"
                        + " ORDER BY ORDINAL_POSITION", String.class);
        assertThat(columns).containsExactly("ASSIGNED_TO_USER_ID", "STATUS", "DUE_DATE");
    }
}
