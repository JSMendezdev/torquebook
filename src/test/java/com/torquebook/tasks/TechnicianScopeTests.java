package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.Role;
import com.torquebook.equipment.EquipmentNotFoundException;
import com.torquebook.equipment.StatusFilter;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.test.context.support.WithUserDetails;

/**
 * Part 6C: a Technician sees only the tasks assigned to them, and only the equipment that has
 * an OPEN task assigned to them. Everything else is 404, including other work in their own
 * work center.
 *
 * myTask: compressor (Bay A) / TC-001, assigned to demo.tech.
 * sameBayOtherPersons: compressor / TC-002, assigned to the supervisor.
 * sameBayUnassigned: lift (a second Bay A machine) / TC-003, assigned to nobody.
 * bayBTask: pump (Bay B), assigned to techB. foreign: another business.
 */
class TechnicianScopeTests extends TaskTestBase {

    MaintenanceTask myTask, sameBayOtherPersons, sameBayUnassigned, bayBTask, foreign;
    Equipment lift;
    AppUser techB;

    @BeforeEach
    void work() {
        techB = users.save(new AppUser(demo, "tech.b", "h", "Blake BayB", Role.TECHNICIAN, bayB.getDepartment(), bayB));
        lift = add(bayA, "Two Post Lift", "LF-1");
        myTask = scheduled(compressor, tc001, 5);
        sameBayOtherPersons = scheduled(compressor, tc002, 6);
        sameBayUnassigned = scheduled(lift, tc003, 7);
        bayBTask = scheduled(pump, tc004, -3);
        foreign = foreignTask();
        taskService.assign(supervisor, myTask.getId(), tech.getId());
        taskService.assign(supervisor, sameBayOtherPersons.getId(), supervisor.getId());
        taskService.assign(manager, bayBTask.getId(), techB.getId());
    }

    private List<String> taskCodes(AppUser u, TaskFilter f) {
        return taskService.listVisibleTo(u, "", f, 0).getContent().stream()
                .map(t -> t.getEquipment().getEquipmentCode() + "/" + t.getTaskCard().getCardCode()).toList();
    }

    private List<String> equipmentCodes(AppUser u, StatusFilter f) {
        return service.listVisibleTo(u, "", f, 0).getContent().stream().map(Equipment::getEquipmentCode).toList();
    }

    // ================= tasks =================

    @Test
    void technicianSeesOnlyTheTasksAssignedToThem() {
        assertThat(taskCodes(tech, TaskFilter.OPEN)).containsExactly("EQ-001/TC-001");
        assertThat(taskCodes(tech, TaskFilter.ALL)).containsExactly("EQ-001/TC-001");
        assertThat(taskCodes(techB, TaskFilter.OPEN)).containsExactly("EQ-004/TC-004");
        assertThat(taskService.requireVisibleTo(tech, myTask.getId()).getId()).isEqualTo(myTask.getId());
        for (MaintenanceTask t : new MaintenanceTask[] {sameBayOtherPersons, sameBayUnassigned, bayBTask, foreign}) {
            assertThatThrownBy(() -> taskService.requireVisibleTo(tech, t.getId())).isInstanceOf(TaskNotFoundException.class);
        }
        assertThatThrownBy(() -> taskService.requireVisibleTo(techB, myTask.getId())).isInstanceOf(TaskNotFoundException.class);
    }

    @Test
    void searchAndFiltersNeverShowATechnicianSomeoneElsesTask() {
        for (TaskFilter f : TaskFilter.values()) {
            assertThat(taskService.listVisibleTo(tech, "tc-002", f, 0).getContent()).isEmpty();
            assertThat(taskService.listVisibleTo(tech, "pump", f, 0).getContent()).isEmpty();
            assertThat(taskService.listVisibleTo(tech, "lift", f, 0).getContent()).isEmpty();
        }
    }

    @Test
    void aTaskLeavesTheTechniciansViewWhenItIsReassignedOrUnassigned() {
        taskService.assign(supervisor, myTask.getId(), supervisor.getId());
        assertThat(taskCodes(tech, TaskFilter.ALL)).isEmpty();
        assertThatThrownBy(() -> taskService.requireVisibleTo(tech, myTask.getId())).isInstanceOf(TaskNotFoundException.class);
        taskService.assign(supervisor, myTask.getId(), tech.getId());
        taskService.unassign(supervisor, myTask.getId());
        assertThatThrownBy(() -> taskService.requireVisibleTo(tech, myTask.getId())).isInstanceOf(TaskNotFoundException.class);
    }

    @Test
    void aCancelledTaskStaysReadableToItsAssigneeButNoLongerOpensTheMachine() {
        taskService.cancel(supervisor, myTask.getId());
        assertThat(taskService.requireVisibleTo(tech, myTask.getId()).isOpen()).isFalse();
        assertThat(taskCodes(tech, TaskFilter.OPEN)).isEmpty();
        assertThat(taskCodes(tech, TaskFilter.CANCELLED)).containsExactly("EQ-001/TC-001");
        assertThat(equipmentCodes(tech, StatusFilter.ALL)).isEmpty();
        assertThatThrownBy(() -> service.requireVisibleTo(tech, compressor.getId())).isInstanceOf(EquipmentNotFoundException.class);
    }

    // ================= equipment =================

    @Test
    void technicianSeesOnlyEquipmentWithAnOpenTaskAssignedToThem() {
        assertThat(equipmentCodes(tech, StatusFilter.CURRENT)).containsExactly("EQ-001");
        assertThat(equipmentCodes(techB, StatusFilter.CURRENT)).containsExactly("EQ-004");
        assertThat(service.requireVisibleTo(tech, compressor.getId()).getEquipmentCode()).isEqualTo("EQ-001");
        for (Equipment e : new Equipment[] {lift, pump, generator, fan, foreignLathe}) {   // lift is in the tech's own bay
            assertThatThrownBy(() -> service.requireVisibleTo(tech, e.getId()))
                    .as(e.getEquipmentCode()).isInstanceOf(EquipmentNotFoundException.class);
        }
        assertThat(service.listVisibleTo(tech, "lift", StatusFilter.ALL, 0).getContent()).isEmpty();
        assertThat(service.listVisibleTo(tech, "FX-001", StatusFilter.ALL, 0).getContent()).isEmpty();
        assertThat(service.listVisibleTo(tech, "compressor", StatusFilter.ALL, 0).getContent()).hasSize(1);
    }

    @Test
    void equipmentAccessEndsWhenTheTaskIsNoLongerTheirs() {
        taskService.assign(supervisor, myTask.getId(), supervisor.getId());
        assertThat(equipmentCodes(tech, StatusFilter.ALL)).isEmpty();
        assertThatThrownBy(() -> service.requireVisibleTo(tech, compressor.getId())).isInstanceOf(EquipmentNotFoundException.class);
        taskService.assign(supervisor, sameBayUnassigned.getId(), tech.getId());
        assertThat(equipmentCodes(tech, StatusFilter.ALL)).containsExactly("LF-1");
    }

    @Test
    void aMachineAppearsOnceEvenWithTwoTasksAssigned() {
        taskService.assign(supervisor, sameBayOtherPersons.getId(), tech.getId());
        assertThat(equipmentCodes(tech, StatusFilter.CURRENT)).containsExactly("EQ-001");
        assertThat(service.listVisibleTo(tech, "", StatusFilter.CURRENT, 0).getTotalElements()).isEqualTo(1);
    }

    @Test
    void otherRolesKeepTheirWorkCenterAndDepartmentScope() {
        assertThat(taskCodes(supervisor, TaskFilter.OPEN)).containsExactly("EQ-001/TC-001", "EQ-001/TC-002", "LF-1/TC-003");
        assertThat(taskCodes(manager, TaskFilter.OPEN)).hasSize(4);
        assertThat(equipmentCodes(supervisor, StatusFilter.CURRENT)).containsExactly("EQ-001", "LF-1");
        assertThatThrownBy(() -> taskService.requireVisibleTo(supervisor, bayBTask.getId())).isInstanceOf(TaskNotFoundException.class);
    }

    // ================= the pages =================

    @Test
    @WithUserDetails("demo.tech")
    void technicianPagesShowOwnWorkOnly() throws Exception {
        mvc.perform(get("/tasks")).andExpect(status().isOk())
                .andExpect(content().string(containsString("You see only the maintenance tasks assigned to you.")))
                .andExpect(content().string(containsString("TC-001 Air Compressor - Monthly Inspection")))
                .andExpect(content().string(containsString("(<span>1</span> total)")))
                .andExpect(content().string(not(containsString("TC-002"))))
                .andExpect(content().string(not(containsString("LF-1"))))
                .andExpect(content().string(not(containsString("No maintenance is assigned to you right now."))));
        mvc.perform(get("/tasks/" + myTask.getId())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Power off and lock out.")))
                .andExpect(content().string(containsString("Taylor Technician")))
                .andExpect(content().string(not(containsString("id=\"assign-link\""))))
                .andExpect(content().string(not(containsString("id=\"unassign-form\""))))
                .andExpect(content().string(not(containsString("id=\"cancel-form\""))));
        mvc.perform(get("/equipment")).andExpect(status().isOk())
                .andExpect(content().string(containsString("EQ-001")))
                .andExpect(content().string(containsString("(<span>1</span> total)")))
                .andExpect(content().string(not(containsString("LF-1"))))
                .andExpect(content().string(not(containsString("Register equipment"))));
        mvc.perform(get("/equipment/" + compressor.getId())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Shop Air Compressor")))
                .andExpect(content().string(not(containsString("id=\"edit-link\""))))
                .andExpect(content().string(not(containsString("id=\"retire-form\""))))
                .andExpect(content().string(not(containsString("id=\"schedule-link\""))));
    }

    @Test
    @WithUserDetails("demo.tech")
    void technicianGets404ForOtherWorkEvenInOwnWorkCenter() throws Exception {
        for (MaintenanceTask t : new MaintenanceTask[] {sameBayOtherPersons, sameBayUnassigned, bayBTask, foreign}) {
            mvc.perform(get("/tasks/" + t.getId())).andExpect(status().isNotFound());
        }
        for (Equipment e : new Equipment[] {lift, pump, generator, foreignLathe}) {
            mvc.perform(get("/equipment/" + e.getId())).andExpect(status().isNotFound());
        }
    }

    @Test
    @WithUserDetails("demo.tech")
    void seeingAssignedWorkGrantsNoRightToChangeIt() throws Exception {
        Long task = myTask.getId();
        Long machine = compressor.getId();
        mvc.perform(post("/tasks/" + task + "/cancel").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/tasks/" + task + "/assign").with(csrf()).param("userId", tech.getId().toString()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/tasks/" + task + "/unassign").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(get("/tasks/new").param("equipmentId", machine.toString())).andExpect(status().isForbidden());
        mvc.perform(get("/equipment/" + machine + "/edit")).andExpect(status().isForbidden());
        mvc.perform(post("/equipment/" + machine + "/retire").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(get("/org")).andExpect(status().isForbidden());
        assertThat(fresh(myTask).isOpen()).isTrue();
        assertThat(fresh(myTask).isAssignedTo(tech)).isTrue();
    }

    @Test
    @WithUserDetails("demo.tech")
    void technicianWithNothingAssignedStillGetsTheFriendlyEmptyPages() throws Exception {
        taskService.unassign(supervisor, myTask.getId());
        mvc.perform(get("/tasks")).andExpect(status().isOk())
                .andExpect(content().string(containsString("No maintenance is assigned to you right now.")));
        mvc.perform(get("/equipment")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Nothing is assigned to you right now.")));
        mvc.perform(get("/tasks/mine")).andExpect(status().isOk());
    }
}
