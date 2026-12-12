package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.Equipment;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.TaskCard;
import com.torquebook.domain.TaskStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Part 5E: the maintenance task pages for all four roles.
 * Each test starts with three tasks: compressor (Bay A, due in 5 days), pump (Bay B, 3 days
 * overdue), generator (Facilities, due in 30 days), plus one task in another business.
 */
class TaskPageTests extends TaskTestBase {

    @Autowired UserDetailsService accounts;

    MaintenanceTask bayATask, bayBTask, facilitiesTask, foreign;

    @BeforeEach
    void threeTasks() {
        bayATask = scheduled(compressor, tc001, 5);
        bayBTask = scheduled(pump, tc004, -3);
        facilitiesTask = scheduled(generator, tc002, 30);
        foreign = foreignTask();
    }

    private void sees(MaintenanceTask t) throws Exception {
        mvc.perform(get("/tasks/" + t.getId())).andExpect(status().isOk())
                .andExpect(content().string(containsString(t.getEquipment().getEquipmentCode())));
    }

    private void gets404(MaintenanceTask t) throws Exception {
        mvc.perform(get("/tasks/" + t.getId())).andExpect(status().isNotFound());
    }

    // ================= the list =================

    @Test
    @WithUserDetails("demo.admin")
    void administratorListsEveryTaskOfOwnBusinessSoonestFirst() throws Exception {
        mvc.perform(get("/tasks")).andExpect(status().isOk())
                .andExpect(content().string(containsString("EQ-001 Shop Air Compressor")))
                .andExpect(content().string(containsString("EQ-004 Hydraulic Pump")))
                .andExpect(content().string(containsString("EQ-002 Backup Generator")))
                .andExpect(content().string(containsString("TC-004 Hydraulic Pump - Weekly Fluid and Leak Check")))
                .andExpect(content().string(containsString("(<span>3</span> total)")))
                .andExpect(content().string(containsString("OVERDUE")))
                .andExpect(content().string(containsString("href=\"/tasks/" + bayATask.getId() + "\"")))
                .andExpect(content().string(not(containsString("Foreign"))))
                .andExpect(content().string(not(containsString("FX-001"))));
    }

    @Test
    @WithUserDetails("demo.manager")
    void departmentManagerListsOwnDepartmentOnly() throws Exception {
        mvc.perform(get("/tasks")).andExpect(status().isOk())
                .andExpect(content().string(containsString("EQ-001")))
                .andExpect(content().string(containsString("EQ-004")))
                .andExpect(content().string(not(containsString("EQ-002"))))
                .andExpect(content().string(containsString("(<span>2</span> total)")));
        mvc.perform(get("/tasks").param("q", "generator").param("show", "all"))
                .andExpect(content().string(containsString("No results.")));
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorListsOwnWorkCenterOnly() throws Exception {
        mvc.perform(get("/tasks")).andExpect(status().isOk())
                .andExpect(content().string(containsString("EQ-001")))
                .andExpect(content().string(not(containsString("EQ-004"))))
                .andExpect(content().string(not(containsString("EQ-002"))))
                .andExpect(content().string(not(containsString("OVERDUE"))));
    }

    @Test
    @WithUserDetails("demo.tech")
    void technicianGetsAFriendlyEmptyStateNotAnError() throws Exception {
        mvc.perform(get("/tasks")).andExpect(status().isOk())
                .andExpect(content().string(containsString("No maintenance is assigned to you right now.")))
                .andExpect(content().string(not(containsString("EQ-00"))));
        mvc.perform(get("/tasks").param("q", "EQ-001").param("show", "all")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Shop Air Compressor"))));
        // reading cards is allowed, and gives no way into tasks or equipment
        mvc.perform(get("/task-cards/" + tc001.getId())).andExpect(status().isOk());
        mvc.perform(get("/equipment/" + compressor.getId())).andExpect(status().isNotFound());
    }

    @Test
    @WithUserDetails("demo.admin")
    void filtersAndSearchWork() throws Exception {
        taskService.cancel(admin, facilitiesTask.getId());
        mvc.perform(get("/tasks").param("show", "overdue"))
                .andExpect(content().string(containsString("EQ-004")))
                .andExpect(content().string(not(containsString("EQ-001"))));
        mvc.perform(get("/tasks").param("show", "cancelled"))
                .andExpect(content().string(containsString("EQ-002")))
                .andExpect(content().string(containsString(">Cancelled</span></td>")))
                .andExpect(content().string(not(containsString("EQ-001"))));
        mvc.perform(get("/tasks").param("show", "all")).andExpect(content().string(containsString("(<span>3</span> total)")));
        mvc.perform(get("/tasks").param("show", "garbage")).andExpect(content().string(containsString("(<span>2</span> total)")));
        mvc.perform(get("/tasks").param("q", "tc-001")).andExpect(content().string(containsString("(<span>1</span> total)")));
        mvc.perform(get("/tasks").param("q", "<script>alert(1)</script>")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("<script>alert(1)</script>"))));
        mvc.perform(get("/tasks").param("page", "abc")).andExpect(status().isBadRequest());
        mvc.perform(get("/tasks").param("page", "-3")).andExpect(status().isOk());
    }

    @Test
    @WithUserDetails("demo.manager")
    void longListsArePagedAndLinksKeepSearchAndFilter() throws Exception {
        for (int i = 1; i <= 30; i++) {
            Equipment m = add(bayB, "Paging Machine " + i, String.format("PM-%02d", i));
            taskService.schedule(admin, m.getId(), tc004.getId(), inDays(40 + i));
        }
        mvc.perform(get("/tasks").param("q", "paging").param("show", "all")).andExpect(status().isOk())
                .andExpect(content().string(containsString("(<span>30</span> total)")))
                .andExpect(content().string(containsString("/tasks?q=paging&amp;page=1&amp;show=all")))
                .andExpect(content().string(not(containsString("EQ-001"))));
        mvc.perform(get("/tasks").param("page", "1")).andExpect(content().string(containsString(">Previous</a>")));
    }

    // ================= one task =================

    @Test
    @WithUserDetails("demo.admin")
    void administratorSeesOwnBusinesssTasksButNotAnotherBusinesss() throws Exception {
        sees(bayATask); sees(bayBTask); sees(facilitiesTask);
        gets404(foreign);
    }

    @Test
    @WithUserDetails("demo.manager")
    void departmentManagerSeesOwnDepartmentsTasksOnly() throws Exception {
        sees(bayATask); sees(bayBTask);
        gets404(facilitiesTask);   // another department
        gets404(foreign);          // another business
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorSeesOwnWorkCentersTasksOnly() throws Exception {
        sees(bayATask);
        gets404(bayBTask);         // sibling work center
        gets404(facilitiesTask);   // another department
        gets404(foreign);          // another business
    }

    @Test
    @WithUserDetails("demo.tech")
    void technicianGets404ForEveryTaskUntilAssignmentExists() throws Exception {
        gets404(bayATask); gets404(bayBTask); gets404(facilitiesTask); gets404(foreign);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/tasks/abc", "/tasks/-1", "/tasks/1.5", "/tasks/999999999", "/tasks/99999999999999999999999"})
    @WithUserDetails("demo.admin")
    void badTaskIdsAre404NotAServerError(String url) throws Exception {
        mvc.perform(get(url)).andExpect(status().isNotFound());
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void detailShowsMachineCardStepsSafetyAndDueDate() throws Exception {
        mvc.perform(get("/tasks/" + bayATask.getId())).andExpect(status().isOk())
                .andExpect(content().string(containsString("EQ-001 Shop Air Compressor")))
                .andExpect(content().string(containsString("Bay A (Shop Floor)")))
                .andExpect(content().string(containsString("TC-001 Air Compressor - Monthly Inspection")))
                .andExpect(content().string(containsString(today.plusDays(5).toString())))
                .andExpect(content().string(containsString("Power off and lock out.")))
                .andExpect(content().string(containsString("hearing protection")))
                .andExpect(content().string(containsString("Alex Admin")))
                .andExpect(content().string(containsString("id=\"cancel-form\"")))
                .andExpect(content().string(not(containsString("OVERDUE"))));
    }

    @Test
    @WithUserDetails("demo.manager")
    void overdueTaskIsMarkedOnItsDetailPage() throws Exception {
        mvc.perform(get("/tasks/" + bayBTask.getId())).andExpect(content().string(containsString("OVERDUE")));
    }

    // ================= scheduling =================

    private MockHttpServletRequestBuilder submit(Equipment machine, TaskCard card, String dueDate) {
        return post("/tasks").with(csrf()).param("equipmentId", machine.getId().toString())
                .param("taskCardId", card.getId().toString()).param("dueDate", dueDate);
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorSchedulesInOwnWorkCenterFromTheMachinesPage() throws Exception {
        mvc.perform(get("/equipment/" + compressor.getId())).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/tasks/new?equipmentId=" + compressor.getId() + "\"")));
        mvc.perform(get("/tasks/new").param("equipmentId", compressor.getId().toString())).andExpect(status().isOk())
                .andExpect(content().string(containsString("EQ-001 Shop Air Compressor")))
                .andExpect(content().string(containsString("TC-002 - Backup Generator - Quarterly Load Test")))
                .andExpect(content().string(containsString("type=\"date\"")))
                .andExpect(content().string(not(containsString("Foreign"))));
        long before = tasks.count();
        String location = mvc.perform(submit(compressor, tc002, inDays(14)))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("message", "Maintenance scheduled."))
                .andReturn().getResponse().getRedirectedUrl();
        assertThat(tasks.count()).isEqualTo(before + 1);
        mvc.perform(get(location)).andExpect(status().isOk())
                .andExpect(content().string(containsString("TC-002")))
                .andExpect(content().string(containsString(today.plusDays(14).toString())));
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorGets404ForMachinesOutsideOwnWorkCenterOrBusiness() throws Exception {
        long before = tasks.count();
        for (Equipment m : new Equipment[] {pump, generator, foreignLathe}) {
            mvc.perform(get("/tasks/new").param("equipmentId", m.getId().toString())).andExpect(status().isNotFound());
            mvc.perform(submit(m, tc003, inDays(7))).andExpect(status().isNotFound());
        }
        assertThat(tasks.count()).isEqualTo(before);
    }

    @Test
    @WithUserDetails("demo.manager")
    void managerSchedulesInOwnDepartmentAndGets404Elsewhere() throws Exception {
        long before = tasks.count();
        mvc.perform(submit(pump, tc003, inDays(7))).andExpect(status().is3xxRedirection());
        for (Equipment m : new Equipment[] {generator, fan, foreignLathe}) {
            mvc.perform(get("/tasks/new").param("equipmentId", m.getId().toString())).andExpect(status().isNotFound());
            mvc.perform(submit(m, tc003, inDays(7))).andExpect(status().isNotFound());
        }
        assertThat(tasks.count()).isEqualTo(before + 1);
    }

    @Test
    @WithUserDetails("demo.admin")
    void administratorGets404ForAnotherBusinesssMachineAndBadIds() throws Exception {
        long before = tasks.count();
        mvc.perform(get("/tasks/new").param("equipmentId", foreignLathe.getId().toString())).andExpect(status().isNotFound());
        mvc.perform(submit(foreignLathe, tc001, inDays(7))).andExpect(status().isNotFound());
        mvc.perform(get("/tasks/new")).andExpect(status().isNotFound());                        // no machine chosen
        mvc.perform(get("/tasks/new").param("equipmentId", "999999999")).andExpect(status().isNotFound());
        mvc.perform(get("/tasks/new").param("equipmentId", "abc")).andExpect(status().is4xxClientError());
        mvc.perform(post("/tasks").with(csrf()).param("taskCardId", tc001.getId().toString()).param("dueDate", inDays(7)))
                .andExpect(status().isNotFound());
        assertThat(tasks.count()).isEqualTo(before);
    }

    @Test
    @WithUserDetails("demo.admin")
    void ruleErrorsShowTheFormAgainWithAMessageAndNothingIsSaved() throws Exception {
        long before = tasks.count();
        mvc.perform(submit(compressor, tc001, inDays(9))).andExpect(status().isOk())   // TC-001 is already open on it
                .andExpect(content().string(containsString("This machine already has an open task for card TC-001.")));
        mvc.perform(submit(compressor, tc003, "")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Due date is required.")));
        mvc.perform(submit(compressor, tc003, "not-a-date"))
                .andExpect(content().string(containsString("Enter the due date as a real date.")));
        mvc.perform(submit(compressor, tc003, inDays(-400)))
                .andExpect(content().string(containsString("Due date must be within the last year or the next five years.")));
        mvc.perform(submit(compressor, foreignCard, inDays(7)))                         // another business's card
                .andExpect(content().string(containsString("Choose a task card from the list.")))
                .andExpect(content().string(not(containsString("Foreign Procedure"))));
        mvc.perform(post("/tasks").with(csrf()).param("equipmentId", compressor.getId().toString())
                        .param("taskCardId", "999999999").param("dueDate", inDays(7)))
                .andExpect(content().string(containsString("Choose a task card from the list.")));
        assertThat(tasks.count()).isEqualTo(before);
    }

    @Test
    @WithUserDetails("demo.admin")
    void retiredEquipmentCannotGetNewTasksThroughThePages() throws Exception {
        service.retire(admin, fan.getId());
        long before = tasks.count();
        mvc.perform(get("/tasks/new").param("equipmentId", fan.getId().toString()))
                .andExpect(redirectedUrl("/equipment/" + fan.getId()))
                .andExpect(flash().attribute("error", "Retired equipment cannot get new tasks."));
        mvc.perform(submit(fan, tc003, inDays(7))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Retired equipment cannot get new tasks.")));
        mvc.perform(get("/equipment/" + fan.getId())).andExpect(content().string(not(containsString("id=\"schedule-link\""))));
        assertThat(tasks.count()).isEqualTo(before);
    }

    @Test
    @WithUserDetails("demo.tech")
    void technicianCannotScheduleOrCancel() throws Exception {
        long before = tasks.count();
        mvc.perform(get("/tasks/new").param("equipmentId", compressor.getId().toString())).andExpect(status().isForbidden());
        mvc.perform(submit(compressor, tc002, inDays(7))).andExpect(status().isForbidden());
        mvc.perform(post("/tasks/" + bayATask.getId() + "/cancel").with(csrf())).andExpect(status().isForbidden());
        assertThat(tasks.count()).isEqualTo(before);
        assertThat(fresh(bayATask).isOpen()).isTrue();
    }

    // ================= cancelling =================

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorCancelsInOwnWorkCenterAndGets404Elsewhere() throws Exception {
        String url = "/tasks/" + bayATask.getId();
        mvc.perform(post(url + "/cancel").with(csrf())).andExpect(redirectedUrl(url))
                .andExpect(flash().attribute("message", "Task cancelled."));
        assertThat(fresh(bayATask).getStatus()).isEqualTo(TaskStatus.CANCELLED);
        mvc.perform(get(url)).andExpect(content().string(containsString("Cancelled by demo.supervisor")))
                .andExpect(content().string(not(containsString("id=\"cancel-form\""))));
        mvc.perform(post(url + "/cancel").with(csrf()))
                .andExpect(flash().attribute("error", "Only an open task can be cancelled."));
        for (MaintenanceTask t : new MaintenanceTask[] {bayBTask, facilitiesTask, foreign}) {
            mvc.perform(post("/tasks/" + t.getId() + "/cancel").with(csrf())).andExpect(status().isNotFound());
            assertThat(fresh(t).isOpen()).isTrue();
        }
    }

    @Test
    @WithUserDetails("demo.manager")
    void managerGets404CancellingAnotherDepartmentsOrBusinesssTask() throws Exception {
        mvc.perform(post("/tasks/" + facilitiesTask.getId() + "/cancel").with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/tasks/" + foreign.getId() + "/cancel").with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/tasks/" + bayBTask.getId() + "/cancel").with(csrf())).andExpect(status().is3xxRedirection());
        assertThat(fresh(facilitiesTask).isOpen()).isTrue();
        assertThat(fresh(foreign).isOpen()).isTrue();
        assertThat(fresh(bayBTask).isOpen()).isFalse();
    }

    @Test
    @WithUserDetails("demo.admin")
    void adminGets404CancellingAnotherBusinesssTaskAndCancelNeedsAPostWithAToken() throws Exception {
        mvc.perform(post("/tasks/" + foreign.getId() + "/cancel").with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/tasks/abc/cancel").with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/tasks/" + bayATask.getId() + "/cancel")).andExpect(status().isForbidden());   // no token
        mvc.perform(get("/tasks/" + bayATask.getId() + "/cancel")).andExpect(status().is4xxClientError());
        assertThat(fresh(bayATask).isOpen()).isTrue();
        assertThat(fresh(foreign).isOpen()).isTrue();
    }

    // ================= the two equipment rules, through the pages =================

    @Test
    @WithUserDetails("demo.admin")
    void movingAMachineWithOpenTasksShowsAClearMessage() throws Exception {
        mvc.perform(post("/equipment/" + compressor.getId()).with(csrf())
                        .param("workCenterId", bayB.getId().toString())
                        .param("name", "Shop Air Compressor").param("equipmentCode", "EQ-001").param("status", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("This equipment has 1 open maintenance task.")))
                .andExpect(content().string(containsString("before moving the equipment to another work center")));
        em.flush();
        em.clear();
        assertThat(equipment.findById(compressor.getId()).orElseThrow().getWorkCenter().getName()).isEqualTo("Bay A");
    }

    @Test
    @WithUserDetails("demo.admin")
    void retiringAMachineSaysHowManyTasksWereCancelled() throws Exception {
        mvc.perform(post("/equipment/" + pump.getId() + "/retire").with(csrf()))
                .andExpect(flash().attribute("message", "Equipment \"EQ-004\" retired. 1 open task was cancelled."));
        assertThat(fresh(bayBTask).getStatus()).isEqualTo(TaskStatus.CANCELLED);
        mvc.perform(get("/tasks/" + bayBTask.getId())).andExpect(content().string(containsString("Equipment retired")));
    }

    // ================= header and anonymous =================

    @ParameterizedTest
    @ValueSource(strings = {"demo.admin", "demo.manager", "demo.supervisor", "demo.tech"})
    void everyRoleHasATasksLinkInTheHeader(String username) throws Exception {
        mvc.perform(get("/dashboard").with(user(accounts.loadUserByUsername(username))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/tasks\"")));
    }

    @Test
    void anonymousIsSentToLogin() throws Exception {
        mvc.perform(get("/tasks")).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/tasks/" + bayATask.getId())).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/tasks/new").param("equipmentId", compressor.getId().toString())).andExpect(redirectedUrl("/login"));
        mvc.perform(submit(compressor, tc002, inDays(7))).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/tasks/" + bayATask.getId() + "/cancel").with(csrf())).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/login")).andExpect(content().string(not(containsString("href=\"/tasks\""))));
    }
}
