package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Part 6B: the assign form, unassign, and "My tasks", through the web layer.
 * Tasks: bayATask (compressor), bayBTask (pump), facilitiesTask (generator), foreign.
 * People: supervisor and tech in Bay A (seeded); techB in Bay B; foreignTech in another business.
 */
class TaskAssignPageTests extends TaskTestBase {

    MaintenanceTask bayATask, bayBTask, facilitiesTask, foreign;
    AppUser techB, foreignTech;

    @BeforeEach
    void tasksAndPeople() {
        bayATask = scheduled(compressor, tc001, 5);
        bayBTask = scheduled(pump, tc004, -3);
        facilitiesTask = scheduled(generator, tc002, 30);
        foreign = foreignTask();
        techB = users.save(new AppUser(demo, "tech.b", "h", "Blake BayB", Role.TECHNICIAN, bayB.getDepartment(), bayB));
        foreignTech = users.save(new AppUser(otherBusiness, "foreign.tech", "h", "Foreign Tech", Role.TECHNICIAN,
                foreignWc.getDepartment(), foreignWc));
    }

    private MockHttpServletRequestBuilder assign(MaintenanceTask task, AppUser person) {
        return post("/tasks/" + task.getId() + "/assign").with(csrf()).param("userId", person.getId().toString());
    }

    private MockHttpServletRequestBuilder unassign(MaintenanceTask task) {
        return post("/tasks/" + task.getId() + "/unassign").with(csrf());
    }

    // ================= the assign form =================

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorOpensTheFormForOwnWorkCenterAndSeesOnlyEligiblePeople() throws Exception {
        mvc.perform(get("/tasks/" + bayATask.getId())).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/tasks/" + bayATask.getId() + "/assign\"")))
                .andExpect(content().string(containsString("(not assigned)")));
        mvc.perform(get("/tasks/" + bayATask.getId() + "/assign")).andExpect(status().isOk())
                .andExpect(content().string(containsString("EQ-001 Shop Air Compressor")))
                .andExpect(content().string(containsString("Sam Supervisor")))
                .andExpect(content().string(containsString("Taylor Technician")))
                .andExpect(content().string(not(containsString("Blake BayB"))))
                .andExpect(content().string(not(containsString("Morgan Manager"))))
                .andExpect(content().string(not(containsString("Foreign"))));
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorGets404OnTheFormForTasksOutsideOwnWorkCenter() throws Exception {
        for (MaintenanceTask t : new MaintenanceTask[] {bayBTask, facilitiesTask, foreign}) {
            mvc.perform(get("/tasks/" + t.getId() + "/assign")).andExpect(status().isNotFound());
        }
    }

    @Test
    @WithUserDetails("demo.manager")
    void managerOpensTheFormInOwnDepartmentAndGets404Elsewhere() throws Exception {
        mvc.perform(get("/tasks/" + bayBTask.getId() + "/assign")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Blake BayB")))
                .andExpect(content().string(not(containsString("Taylor Technician"))));
        mvc.perform(get("/tasks/" + facilitiesTask.getId() + "/assign")).andExpect(status().isNotFound());
        mvc.perform(get("/tasks/" + foreign.getId() + "/assign")).andExpect(status().isNotFound());
    }

    @Test
    @WithUserDetails("demo.admin")
    void adminFormSaysSoWhenNobodyIsEligibleAndHandlesBadIdsAndClosedTasks() throws Exception {
        // A new work center with a machine and a task, but no people in it.
        Equipment spare = add(org.createWorkCenter(demo, bayA.getDepartment(), "Empty Bay"), "Spare Press", "SP-001");
        MaintenanceTask nobodyThere = scheduled(spare, tc001, 3);
        mvc.perform(get("/tasks/" + nobodyThere.getId() + "/assign")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Nobody in this work center can be given a task yet.")));
        mvc.perform(get("/tasks/" + foreign.getId() + "/assign")).andExpect(status().isNotFound());
        mvc.perform(get("/tasks/abc/assign")).andExpect(status().isNotFound());
        mvc.perform(get("/tasks/999999999/assign")).andExpect(status().isNotFound());
        taskService.cancel(admin, bayATask.getId());
        mvc.perform(get("/tasks/" + bayATask.getId() + "/assign"))
                .andExpect(redirectedUrl("/tasks/" + bayATask.getId()))
                .andExpect(flash().attribute("error", "Only an open task can be assigned."));
        mvc.perform(get("/tasks/" + bayATask.getId())).andExpect(content().string(not(containsString("id=\"assign-link\""))));
    }

    // ================= assigning =================

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorAssignsReassignsToSelfAndUnassigns() throws Exception {
        String url = "/tasks/" + bayATask.getId();
        mvc.perform(assign(bayATask, tech)).andExpect(redirectedUrl(url))
                .andExpect(flash().attribute("message", "Assigned to Taylor Technician."));
        assertThat(fresh(bayATask).isAssignedTo(tech)).isTrue();
        mvc.perform(get(url)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Taylor Technician")))
                .andExpect(content().string(containsString("assigned by <span>Sam Supervisor</span>")))
                .andExpect(content().string(containsString("Reassign this task")))
                .andExpect(content().string(containsString("id=\"unassign-form\"")));
        mvc.perform(get("/tasks")).andExpect(content().string(containsString("<td>Taylor Technician</td>")));
        mvc.perform(get(url + "/assign")).andExpect(content().string(containsString("selected=\"selected\">Taylor Technician")));

        mvc.perform(assign(bayATask, supervisor))
                .andExpect(flash().attribute("message", "Assigned to Sam Supervisor."));
        assertThat(fresh(bayATask).isAssignedTo(supervisor)).isTrue();

        mvc.perform(unassign(bayATask)).andExpect(redirectedUrl(url))
                .andExpect(flash().attribute("message", "Task is no longer assigned."));
        assertThat(fresh(bayATask).getAssignedTo()).isNull();
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorGets404ForTasksAndPeopleOutsideOwnWorkCenterOrBusiness() throws Exception {
        // out-of-scope tasks, even with an eligible person
        mvc.perform(assign(bayBTask, techB)).andExpect(status().isNotFound());
        mvc.perform(assign(facilitiesTask, tech)).andExpect(status().isNotFound());
        mvc.perform(assign(foreign, foreignTech)).andExpect(status().isNotFound());
        mvc.perform(unassign(bayBTask)).andExpect(status().isNotFound());
        mvc.perform(unassign(foreign)).andExpect(status().isNotFound());
        // an in-scope task, but a person from another work center or another business
        mvc.perform(assign(bayATask, techB)).andExpect(status().isNotFound());
        mvc.perform(assign(bayATask, foreignTech)).andExpect(status().isNotFound());
        for (MaintenanceTask t : new MaintenanceTask[] {bayATask, bayBTask, facilitiesTask, foreign}) {
            assertThat(fresh(t).getAssignedTo()).isNull();
        }
    }

    @Test
    @WithUserDetails("demo.manager")
    void managerAssignsInOwnDepartmentAndGets404ForAnotherDepartmentOrBusiness() throws Exception {
        mvc.perform(assign(bayBTask, techB)).andExpect(status().is3xxRedirection());
        assertThat(fresh(bayBTask).isAssignedTo(techB)).isTrue();
        mvc.perform(assign(facilitiesTask, tech)).andExpect(status().isNotFound());       // another department's task
        mvc.perform(assign(foreign, tech)).andExpect(status().isNotFound());              // another business's task
        mvc.perform(assign(bayATask, foreignTech)).andExpect(status().isNotFound());      // another business's person
        assertThat(fresh(facilitiesTask).getAssignedTo()).isNull();
        assertThat(fresh(foreign).getAssignedTo()).isNull();
        assertThat(fresh(bayATask).getAssignedTo()).isNull();
    }

    @Test
    @WithUserDetails("demo.admin")
    void adminGets404ForAnotherBusinesssTaskOrPersonAndForUnknownIds() throws Exception {
        mvc.perform(assign(foreign, foreignTech)).andExpect(status().isNotFound());
        mvc.perform(assign(bayATask, foreignTech)).andExpect(status().isNotFound());
        mvc.perform(post("/tasks/" + bayATask.getId() + "/assign").with(csrf()).param("userId", "999999999"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/tasks/" + bayATask.getId() + "/assign").with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/tasks/" + bayATask.getId() + "/assign").with(csrf()).param("userId", "abc"))
                .andExpect(status().is4xxClientError());
        mvc.perform(post("/tasks/abc/assign").with(csrf()).param("userId", tech.getId().toString()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/tasks/999999999/unassign").with(csrf())).andExpect(status().isNotFound());
        assertThat(fresh(bayATask).getAssignedTo()).isNull();
        assertThat(fresh(foreign).getAssignedTo()).isNull();
    }

    @Test
    @WithUserDetails("demo.admin")
    void ineligiblePeopleAreRefusedWithAMessageAndTheFormIsShownAgain() throws Exception {
        for (AppUser notEligible : new AppUser[] {techB, manager, admin}) {   // wrong work center, wrong role, wrong role
            mvc.perform(assign(bayATask, notEligible)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("Choose a person from the list")))
                    .andExpect(content().string(containsString("Taylor Technician")));
        }
        assertThat(fresh(bayATask).getAssignedTo()).isNull();
    }

    @Test
    @WithUserDetails("demo.admin")
    void closedTasksCannotBeAssignedOrUnassignedThroughThePages() throws Exception {
        taskService.assign(admin, bayATask.getId(), tech.getId());
        taskService.cancel(admin, bayATask.getId());
        mvc.perform(assign(bayATask, supervisor)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Only an open task can be assigned.")));
        mvc.perform(unassign(bayATask))
                .andExpect(flash().attribute("error", "Only an open task can be unassigned."));
        assertThat(fresh(bayATask).isAssignedTo(tech)).isTrue();
        mvc.perform(get("/tasks/" + bayATask.getId())).andExpect(content().string(not(containsString("id=\"unassign-form\""))));
    }

    @Test
    @WithUserDetails("demo.tech")
    void technicianCannotAssignOrUnassign() throws Exception {
        mvc.perform(get("/tasks/" + bayATask.getId() + "/assign")).andExpect(status().isForbidden());
        mvc.perform(assign(bayATask, tech)).andExpect(status().isForbidden());
        mvc.perform(unassign(bayATask)).andExpect(status().isForbidden());
        assertThat(fresh(bayATask).getAssignedTo()).isNull();
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void assigningNeedsAPostWithACsrfToken() throws Exception {
        mvc.perform(post("/tasks/" + bayATask.getId() + "/assign").param("userId", tech.getId().toString()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/tasks/" + bayATask.getId() + "/unassign")).andExpect(status().isForbidden());
        mvc.perform(get("/tasks/" + bayATask.getId() + "/unassign")).andExpect(status().is4xxClientError());
        assertThat(fresh(bayATask).getAssignedTo()).isNull();
    }

    // ================= "My tasks" =================

    @Test
    @WithUserDetails("demo.tech")
    void technicianSeesOnlyOwnAssignedTasksOnMyTasks() throws Exception {
        MaintenanceTask other = scheduled(compressor, tc002, 9);
        taskService.assign(supervisor, bayATask.getId(), tech.getId());
        taskService.assign(supervisor, other.getId(), supervisor.getId());
        taskService.assign(manager, bayBTask.getId(), techB.getId());
        mvc.perform(get("/tasks/mine")).andExpect(status().isOk())
                .andExpect(content().string(containsString("My tasks")))
                .andExpect(content().string(containsString("TC-001 Air Compressor - Monthly Inspection")))
                .andExpect(content().string(containsString("(<span>1</span> total)")))
                .andExpect(content().string(not(containsString("TC-002"))))
                .andExpect(content().string(not(containsString("EQ-004"))));
        mvc.perform(get("/tasks/mine").param("q", "pump").param("show", "all"))
                .andExpect(content().string(containsString("No results.")));
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void myTasksIsNotTheSameAsTasksICanSee() throws Exception {
        taskService.assign(supervisor, bayATask.getId(), tech.getId());
        mvc.perform(get("/tasks")).andExpect(content().string(containsString("EQ-001")));              // visible to the supervisor
        mvc.perform(get("/tasks/mine")).andExpect(status().isOk())
                .andExpect(content().string(containsString("No results.")));                           // but not assigned to them
        taskService.assign(supervisor, bayATask.getId(), supervisor.getId());
        mvc.perform(get("/tasks/mine")).andExpect(content().string(containsString("EQ-001")));
    }

    @Test
    @WithUserDetails("demo.tech")
    void myTasksIsPagedAndItsLinksStayOnMyTasks() throws Exception {
        for (int i = 1; i <= 30; i++) {
            Equipment m = add(bayA, "Paging Machine " + i, String.format("PM-%02d", i));
            MaintenanceTask t = taskService.schedule(admin, m.getId(), tc001.getId(), inDays(i));
            taskService.assign(supervisor, t.getId(), tech.getId());
        }
        mvc.perform(get("/tasks/mine")).andExpect(status().isOk())
                .andExpect(content().string(containsString("(<span>30</span> total)")))
                .andExpect(content().string(containsString("/tasks/mine?q=&amp;page=1&amp;show=open")));
        mvc.perform(get("/tasks/mine").param("page", "1")).andExpect(content().string(containsString(">Previous</a>")));
        mvc.perform(get("/tasks/mine").param("page", "abc")).andExpect(status().isBadRequest());
    }

    @Test
    @WithUserDetails("demo.manager")
    void headerHasAMyTasksLink() throws Exception {
        mvc.perform(get("/dashboard")).andExpect(content().string(containsString("href=\"/tasks/mine\"")));
        mvc.perform(get("/tasks/mine")).andExpect(status().isOk());
    }

    @Test
    void anonymousIsSentToLogin() throws Exception {
        mvc.perform(get("/tasks/mine")).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/tasks/" + bayATask.getId() + "/assign")).andExpect(redirectedUrl("/login"));
        mvc.perform(assign(bayATask, tech)).andExpect(redirectedUrl("/login"));
        mvc.perform(unassign(bayATask)).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/login")).andExpect(content().string(not(containsString("/tasks/mine"))));
    }
}
