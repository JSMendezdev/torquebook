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
import com.torquebook.domain.MaintenanceRecord;
import com.torquebook.domain.MaintenanceRecordRepository;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.Role;
import com.torquebook.domain.TaskStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Part 7B: the completion form and the completion record on the task page, through the web
 * layer, for all four roles.
 *
 * Tasks: mine (compressor, Bay A, assigned to demo.tech), sameBayUnassigned (compressor,
 * card TC-002), bayBTask (pump, assigned to techB), facilitiesTask (generator), foreign
 * (another business).
 */
class CompletionPageTests extends TaskTestBase {

    @Autowired MaintenanceRecordRepository records;

    MaintenanceTask mine, sameBayUnassigned, bayBTask, facilitiesTask, foreign;
    AppUser techB;

    @BeforeEach
    void tasksAndPeople() {
        techB = users.save(new AppUser(demo, "tech.b", "h", "Blake BayB", Role.TECHNICIAN, bayB.getDepartment(), bayB));
        mine = scheduled(compressor, tc001, 5);
        sameBayUnassigned = scheduled(compressor, tc002, -4);
        bayBTask = scheduled(pump, tc004, -3);
        facilitiesTask = scheduled(generator, tc002, 30);
        foreign = foreignTask();
        taskService.assign(admin, mine.getId(), tech.getId());
        taskService.assign(admin, bayBTask.getId(), techB.getId());
    }

    private static String formUrl(MaintenanceTask t) {
        return "/tasks/" + t.getId() + "/complete";
    }

    private MockHttpServletRequestBuilder complete(MaintenanceTask t, String notes) {
        return post(formUrl(t)).with(csrf()).param("notes", notes);
    }

    private void formAndPostAre(int expectedStatus, MaintenanceTask... forbidden) throws Exception {
        long before = records.count();
        for (MaintenanceTask t : forbidden) {
            mvc.perform(get(formUrl(t))).andExpect(status().is(expectedStatus));
            mvc.perform(complete(t, "should not be saved")).andExpect(status().is(expectedStatus));
            assertThat(fresh(t).getStatus()).isEqualTo(TaskStatus.OPEN);
        }
        assertThat(records.count()).isEqualTo(before);
    }

    // ================= Technician =================

    @Test
    @WithUserDetails("demo.tech")
    void technicianCompletesOwnTaskFromLinkToConfirmation() throws Exception {
        mvc.perform(get("/tasks/" + mine.getId())).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"" + formUrl(mine) + "\"")))
                .andExpect(content().string(not(containsString("id=\"completion-record\""))));
        mvc.perform(get(formUrl(mine))).andExpect(status().isOk())
                .andExpect(content().string(containsString("EQ-001 Shop Air Compressor")))
                .andExpect(content().string(containsString("TC-001")))
                .andExpect(content().string(containsString("id=\"steps\"")))
                .andExpect(content().string(containsString(tc001.getSteps().get(0).getInstruction())))
                .andExpect(content().string(containsString("id=\"safety\"")))
                .andExpect(content().string(containsString("name=\"notes\"")))
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(containsString("Taylor Technician")));
        mvc.perform(complete(mine, "  Replaced the intake filter.  "))
                .andExpect(redirectedUrl("/tasks/" + mine.getId()))
                .andExpect(flash().attribute("message", "Completion recorded."));

        MaintenanceRecord r = records.findByMaintenanceTaskAndBusiness(mine, demo).orElseThrow();
        assertThat(r.getCompletedBy().getUsername()).isEqualTo("demo.tech");
        assertThat(r.getNotes()).isEqualTo("Replaced the intake filter.");
        assertThat(fresh(mine).getStatus()).isEqualTo(TaskStatus.COMPLETED);

        // The confirmation: the task page now shows the record, and no way to complete it again.
        mvc.perform(get("/tasks/" + mine.getId())).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"completion-record\"")))
                .andExpect(content().string(containsString(">Completed<")))
                .andExpect(content().string(containsString("Replaced the intake filter.")))
                .andExpect(content().string(containsString("TC-001 " + tc001.getTitle() + ", revision " + tc001.getRevision())))
                .andExpect(content().string(containsString("Bay A (Shop Floor)")))
                .andExpect(content().string(not(containsString("id=\"complete-link\""))));
        mvc.perform(get("/tasks").param("show", "completed")).andExpect(status().isOk())
                .andExpect(content().string(containsString("EQ-001 Shop Air Compressor")));
        mvc.perform(get("/tasks/mine")).andExpect(content().string(not(containsString("EQ-001"))));   // no longer open
    }

    @Test
    @WithUserDetails("demo.tech")
    void technicianGets404ForTasksThatAreNotAssignedToThem() throws Exception {
        // unassigned in own bay, another bay, another department, another business
        formAndPostAre(404, sameBayUnassigned, bayBTask, facilitiesTask, foreign);
    }

    // ================= Supervisor =================

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorCompletesAnyOpenTaskInOwnWorkCenter() throws Exception {
        mvc.perform(get("/tasks/" + sameBayUnassigned.getId()))
                .andExpect(content().string(containsString("id=\"complete-link\"")));
        mvc.perform(get(formUrl(sameBayUnassigned))).andExpect(status().isOk());
        mvc.perform(complete(sameBayUnassigned, "")).andExpect(redirectedUrl("/tasks/" + sameBayUnassigned.getId()));
        mvc.perform(complete(mine, "Done by the supervisor.")).andExpect(redirectedUrl("/tasks/" + mine.getId()));
        assertThat(records.findByMaintenanceTaskAndBusiness(sameBayUnassigned, demo).orElseThrow().getNotes()).isNull();
        assertThat(records.findByMaintenanceTaskAndBusiness(mine, demo).orElseThrow().getCompletedBy().getUsername())
                .isEqualTo("demo.supervisor");
        mvc.perform(get("/tasks/" + sameBayUnassigned.getId()))
                .andExpect(content().string(containsString("Sam Supervisor")))
                .andExpect(content().string(containsString("(none)")));
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorGets404OutsideOwnWorkCenter() throws Exception {
        formAndPostAre(404, bayBTask, facilitiesTask, foreign);   // sibling bay, other department, other business
    }

    // ================= Department Manager =================

    @Test
    @WithUserDetails("demo.manager")
    void departmentManagerIsDeniedEverywhere() throws Exception {
        // own department (both bays), another department, another business: always 403
        formAndPostAre(403, mine, sameBayUnassigned, bayBTask, facilitiesTask, foreign);
        mvc.perform(get("/tasks/999999999/complete")).andExpect(status().isForbidden());
        // The manager can read the task, but is offered no way to complete it.
        mvc.perform(get("/tasks/" + mine.getId())).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("id=\"complete-link\""))));
    }

    // ================= Administrator =================

    @Test
    @WithUserDetails("demo.admin")
    void administratorCompletesAnyTaskOfOwnBusinessAndNeverAnotherBusinesss() throws Exception {
        mvc.perform(complete(facilitiesTask, "Corrected by the administrator."))
                .andExpect(redirectedUrl("/tasks/" + facilitiesTask.getId()));
        assertThat(records.findByMaintenanceTaskAndBusiness(facilitiesTask, demo).orElseThrow().getCompletedBy().getUsername())
                .isEqualTo("demo.admin");
        formAndPostAre(404, foreign);
        mvc.perform(get("/tasks/abc/complete")).andExpect(status().isNotFound());
        mvc.perform(get("/tasks/999999999/complete")).andExpect(status().isNotFound());
        mvc.perform(post("/tasks/999999999/complete").with(csrf())).andExpect(status().isNotFound());
    }

    // ================= only once, only open =================

    @Test
    @WithUserDetails("demo.tech")
    void submittingTheFormTwiceRecordsOnlyOnce() throws Exception {
        mvc.perform(complete(mine, "first")).andExpect(flash().attribute("message", "Completion recorded."));
        mvc.perform(complete(mine, "second"))
                .andExpect(redirectedUrl("/tasks/" + mine.getId()))
                .andExpect(flash().attribute("error", "This task has already been completed."));
        assertThat(records.countByMaintenanceTask(mine)).isEqualTo(1);
        assertThat(records.findByMaintenanceTaskAndBusiness(mine, demo).orElseThrow().getNotes()).isEqualTo("first");
        // Opening the form again does not offer a second sign-off either.
        mvc.perform(get(formUrl(mine)))
                .andExpect(redirectedUrl("/tasks/" + mine.getId()))
                .andExpect(flash().attribute("error", "This task has already been completed."));
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void aCancelledTaskCannotBeCompleted() throws Exception {
        taskService.cancel(admin, mine.getId());
        mvc.perform(get(formUrl(mine)))
                .andExpect(redirectedUrl("/tasks/" + mine.getId()))
                .andExpect(flash().attribute("error", "Only an open task can be completed."));
        mvc.perform(complete(mine, "late"))
                .andExpect(redirectedUrl("/tasks/" + mine.getId()))
                .andExpect(flash().attribute("error", "Only an open task can be completed."));
        assertThat(records.count()).isZero();
        assertThat(fresh(mine).getStatus()).isEqualTo(TaskStatus.CANCELLED);
        mvc.perform(get("/tasks/" + mine.getId())).andExpect(content().string(not(containsString("id=\"complete-link\""))));
    }

    // ================= notes =================

    @Test
    @WithUserDetails("demo.tech")
    void notesThatAreTooLongAreRefusedAndKeptInTheForm() throws Exception {
        String tooLong = "n".repeat(2001);
        mvc.perform(complete(mine, tooLong)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Notes must be 2000 characters or fewer.")))
                .andExpect(content().string(containsString(tooLong)))
                .andExpect(content().string(containsString("id=\"complete-form\"")));
        assertThat(records.count()).isZero();
        assertThat(fresh(mine).getStatus()).isEqualTo(TaskStatus.OPEN);
        mvc.perform(complete(mine, "n".repeat(2000))).andExpect(redirectedUrl("/tasks/" + mine.getId()));
        assertThat(records.findByMaintenanceTaskAndBusiness(mine, demo).orElseThrow().getNotes()).hasSize(2000);
    }

    @Test
    @WithUserDetails("demo.tech")
    void notesAreOptionalAndShownAsPlainText() throws Exception {
        mvc.perform(post(formUrl(mine)).with(csrf())).andExpect(redirectedUrl("/tasks/" + mine.getId()));   // no notes field at all
        assertThat(records.findByMaintenanceTaskAndBusiness(mine, demo).orElseThrow().getNotes()).isNull();
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void notesWithHtmlAreEscapedOnThePage() throws Exception {
        mvc.perform(complete(mine, "<script>alert(1)</script>")).andExpect(redirectedUrl("/tasks/" + mine.getId()));
        mvc.perform(get("/tasks/" + mine.getId()))
                .andExpect(content().string(containsString("&lt;script&gt;alert(1)&lt;/script&gt;")))
                .andExpect(content().string(not(containsString("<script>alert(1)</script>"))));
    }

    // ================= what the browser cannot do =================

    @Test
    @WithUserDetails("demo.tech")
    void whoAndWhenComeFromTheServerNotFromTheForm() throws Exception {
        mvc.perform(complete(mine, "forged fields")
                        .param("completedBy", admin.getId().toString())
                        .param("completedByUserId", admin.getId().toString())
                        .param("userId", admin.getId().toString())
                        .param("completedAt", "2020-01-01T00:00:00Z"))
                .andExpect(redirectedUrl("/tasks/" + mine.getId()));
        MaintenanceRecord r = records.findByMaintenanceTaskAndBusiness(mine, demo).orElseThrow();
        assertThat(r.getCompletedBy().getUsername()).isEqualTo("demo.tech");
        assertThat(r.getCompletedAt()).isAfter(java.time.Instant.parse("2026-01-01T00:00:00Z"));
    }

    @Test
    @WithUserDetails("demo.tech")
    void postWithoutCsrfTokenIsRejected() throws Exception {
        mvc.perform(post(formUrl(mine)).param("notes", "x")).andExpect(status().isForbidden());
        assertThat(records.count()).isZero();
        assertThat(fresh(mine).getStatus()).isEqualTo(TaskStatus.OPEN);
    }

    @Test
    void anonymousIsSentToLogin() throws Exception {
        mvc.perform(get(formUrl(mine))).andExpect(redirectedUrl("/login"));
        mvc.perform(complete(mine, "x")).andExpect(redirectedUrl("/login"));
        assertThat(records.count()).isZero();
    }

    @Test
    @WithUserDetails("demo.admin")
    void thereIsNoRouteThatEditsOrDeletesACompletion() throws Exception {
        mvc.perform(complete(mine, "final")).andExpect(redirectedUrl("/tasks/" + mine.getId()));
        for (String url : new String[] {"/tasks/" + mine.getId() + "/complete/edit", "/tasks/" + mine.getId() + "/uncomplete",
                "/tasks/" + mine.getId() + "/reopen"}) {
            mvc.perform(post(url).with(csrf()).param("notes", "changed")).andExpect(status().isNotFound());
        }
        assertThat(records.findByMaintenanceTaskAndBusiness(mine, demo).orElseThrow().getNotes()).isEqualTo("final");
    }
}
