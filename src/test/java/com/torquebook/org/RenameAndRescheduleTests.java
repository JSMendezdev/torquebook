package com.torquebook.org;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Department;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.tasks.CompletionService;
import com.torquebook.tasks.TaskNotFoundException;
import com.torquebook.tasks.TaskRuleException;
import com.torquebook.tasks.TaskTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithUserDetails;

/**
 * Renaming departments and work centers, and changing the due date of an open task.
 * Rolled back after each test.
 */
class RenameAndRescheduleTests extends TaskTestBase {

    @Autowired UserDetailsService logins;
    @Autowired CompletionService completion;

    private Department shopFloor() {
        return bayA.getDepartment();
    }

    private String lastAuditDetail() {
        em.flush();
        return em.createQuery("select a.detail from AuditEvent a order by a.id desc", String.class)
                .setMaxResults(1).getSingleResult();
    }

    // ================= renaming a department =================

    @Test
    void anAdministratorRenamesADepartmentAndEverythingFollows() {
        Long id = shopFloor().getId();
        org.renameDepartment(admin, id, "  Main Workshop  ");
        em.flush();
        em.clear();
        assertThat(departments.findByIdAndBusiness(id, demo).orElseThrow().getName()).isEqualTo("Main Workshop");
        assertThat(departments.existsByBusinessAndNameKey(demo, "main workshop")).isTrue();
        assertThat(departments.existsByBusinessAndNameKey(demo, "shop floor")).isFalse();
        // People and work centers point at the department's id, so they show the new name.
        assertThat(users.findByUsername("demo.manager").orElseThrow().getDepartment().getName()).isEqualTo("Main Workshop");
        assertThat(workCenters.findByIdAndBusiness(bayA.getId(), demo).orElseThrow().getDepartment().getName())
                .isEqualTo("Main Workshop");
        assertThat(lastAuditDetail()).isEqualTo("Department \"Shop Floor\" is now \"Main Workshop\".");
    }

    @Test
    void departmentRenameFollowsEveryNameRule() {
        Long id = shopFloor().getId();
        assertThatThrownBy(() -> org.renameDepartment(admin, id, "")).hasMessage("Name is required.");
        assertThatThrownBy(() -> org.renameDepartment(admin, id, "   ")).hasMessage("Name is required.");
        assertThatThrownBy(() -> org.renameDepartment(admin, id, null)).hasMessage("Name is required.");
        assertThatThrownBy(() -> org.renameDepartment(admin, id, "x".repeat(101)))
                .hasMessage("Name must be 100 characters or fewer.");
        assertThatThrownBy(() -> org.renameDepartment(admin, id, "facilities")).isInstanceOf(DuplicateNameException.class);
        assertThatThrownBy(() -> org.renameDepartment(admin, id, " FACILITIES ")).isInstanceOf(DuplicateNameException.class);
        assertThatThrownBy(() -> org.renameDepartment(admin, id, "Shop Floor")).hasMessage("That is already its name.");
        assertThat(departments.findByIdAndBusiness(id, demo).orElseThrow().getName()).isEqualTo("Shop Floor");
        // Allowed: exactly 100 characters, a change of capital letters only, and a name another business uses.
        org.renameDepartment(admin, id, "SHOP floor");
        org.renameDepartment(admin, id, "Foreign Dept");
        org.renameDepartment(admin, id, "y".repeat(100));
        assertThat(departments.findByIdAndBusiness(id, demo).orElseThrow().getName()).hasSize(100);
    }

    @Test
    void onlyTheAdministratorRenamesAndOnlyInsideTheirOwnBusiness() {
        Long id = shopFloor().getId();
        Long foreignDept = foreignWc.getDepartment().getId();
        for (AppUser u : new AppUser[] {manager, supervisor, tech}) {
            assertThatThrownBy(() -> org.renameDepartment(u, id, "Mine Now")).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> org.renameWorkCenter(u, bayA.getId(), "Mine Now")).isInstanceOf(AccessDeniedException.class);
        }
        assertThatThrownBy(() -> org.renameDepartment(admin, foreignDept, "Taken Over"))
                .isInstanceOf(DepartmentNotAllowedException.class);
        assertThatThrownBy(() -> org.renameDepartment(admin, 999_999_999L, "Nothing")).isInstanceOf(DepartmentNotAllowedException.class);
        assertThatThrownBy(() -> org.renameWorkCenter(admin, foreignWc.getId(), "Taken Over"))
                .hasMessage("That work center does not exist.");
        em.flush();
        em.clear();
        assertThat(departments.findByIdAndBusiness(foreignDept, otherBusiness).orElseThrow().getName()).isEqualTo("Foreign Dept");
        assertThat(workCenters.findByIdAndBusiness(foreignWc.getId(), otherBusiness).orElseThrow().getName()).isEqualTo("Foreign WC");
        assertThat(departments.findByIdAndBusiness(id, demo).orElseThrow().getName()).isEqualTo("Shop Floor");
    }

    // ================= renaming a work center =================

    @Test
    void anAdministratorRenamesAWorkCenterWithTheSameRules() {
        Long id = bayA.getId();
        assertThatThrownBy(() -> org.renameWorkCenter(admin, id, "  ")).hasMessage("Name is required.");
        assertThatThrownBy(() -> org.renameWorkCenter(admin, id, "x".repeat(101)))
                .hasMessage("Name must be 100 characters or fewer.");
        assertThatThrownBy(() -> org.renameWorkCenter(admin, id, "bay b")).isInstanceOf(DuplicateNameException.class);
        assertThatThrownBy(() -> org.renameWorkCenter(admin, id, "Bay A")).hasMessage("That is already its name.");
        org.renameWorkCenter(admin, id, " Bay One ");
        em.flush();
        em.clear();
        assertThat(workCenters.findByIdAndBusiness(id, demo).orElseThrow().getName()).isEqualTo("Bay One");
        assertThat(workCenters.existsByBusinessAndNameKey(demo, "bay a")).isFalse();
        assertThat(users.findByUsername("demo.tech").orElseThrow().getWorkCenter().getName()).isEqualTo("Bay One");
        assertThat(lastAuditDetail()).isEqualTo("Work center \"Bay A\" is now \"Bay One\".");
        // The old name is free again.
        assertThat(org.createWorkCenter(admin, shopFloor().getId(), "Bay A").getName()).isEqualTo("Bay A");
    }

    @Test
    @WithUserDetails("demo.admin")
    void theAdministratorRenamesFromTheOrganizationPages() throws Exception {
        Long dept = shopFloor().getId();
        mvc.perform(get("/org/departments")).andExpect(status().isOk())
                .andExpect(content().string(containsString("action=\"/org/departments/" + dept + "/rename\"")));
        mvc.perform(post("/org/departments/" + dept + "/rename").with(csrf()).param("name", "Workshop"))
                .andExpect(redirectedUrl("/org/departments"))
                .andExpect(flash().attribute("message", "Department renamed to \"Workshop\"."));
        mvc.perform(post("/org/departments/" + dept + "/rename").with(csrf()).param("name", "facilities"))
                .andExpect(flash().attributeExists("error"));
        mvc.perform(post("/org/departments/" + dept + "/rename").with(csrf())).andExpect(flash().attribute("error", "Name is required."));
        mvc.perform(get("/org/work-centers")).andExpect(status().isOk())
                .andExpect(content().string(containsString("action=\"/org/work-centers/" + bayA.getId() + "/rename\"")))
                .andExpect(content().string(containsString("Bay A (Workshop)")));
        mvc.perform(post("/org/work-centers/" + bayA.getId() + "/rename").with(csrf()).param("name", "<b>Bay</b>"))
                .andExpect(flash().attributeExists("message"));
        mvc.perform(get("/org/work-centers")).andExpect(content().string(containsString("&lt;b&gt;Bay&lt;/b&gt;")))
                .andExpect(content().string(not(containsString("<b>Bay</b>"))));
        mvc.perform(post("/org/work-centers/" + foreignWc.getId() + "/rename").with(csrf()).param("name", "Stolen"))
                .andExpect(flash().attribute("error", "That work center does not exist."));
    }

    @Test
    void othersSeeNoRenameFormAndAreRefused() throws Exception {
        for (String who : new String[] {"demo.manager", "demo.supervisor"}) {
            var session = user(logins.loadUserByUsername(who));
            mvc.perform(get("/org/departments").with(session)).andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("/rename"))));
            mvc.perform(get("/org/work-centers").with(session)).andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("/rename"))));
            mvc.perform(post("/org/departments/" + shopFloor().getId() + "/rename").with(csrf()).with(session).param("name", "X"))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/org/work-centers/" + bayA.getId() + "/rename").with(csrf()).with(session).param("name", "X"))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post("/org/departments/" + shopFloor().getId() + "/rename").with(user(logins.loadUserByUsername("demo.admin")))
                .param("name", "No Token")).andExpect(status().isForbidden());
        assertThat(departments.existsByBusinessAndNameKey(demo, "shop floor")).isTrue();
    }

    // ================= changing a due date =================

    @Test
    void theDueDateOfAnOpenTaskCanBeMovedAndTheLogKeepsBothDates() {
        MaintenanceTask t = scheduled(compressor, tc001, 3);
        taskService.reschedule(supervisor, t.getId(), inDays(10));
        em.flush();
        em.clear();
        assertThat(fresh(t).getDueDate()).isEqualTo(today.plusDays(10));
        assertThat(lastAuditDetail()).contains("Task " + t.getId(), "due date moved from " + today.plusDays(3) + " to " + today.plusDays(10));
        // Into the past is allowed within the same limits as scheduling: the task is then overdue.
        taskService.reschedule(manager, t.getId(), inDays(-2));
        assertThat(fresh(t).isOverdue(today)).isTrue();
    }

    @Test
    void aNewDueDateFollowsTheSameRulesAsScheduling() {
        MaintenanceTask t = scheduled(compressor, tc001, 3);
        Long id = t.getId();
        assertThatThrownBy(() -> taskService.reschedule(admin, id, "")).hasMessage("Due date is required.");
        assertThatThrownBy(() -> taskService.reschedule(admin, id, null)).hasMessage("Due date is required.");
        assertThatThrownBy(() -> taskService.reschedule(admin, id, "next week")).hasMessage("Enter the due date as a real date.");
        assertThatThrownBy(() -> taskService.reschedule(admin, id, "2026-02-30")).hasMessage("Enter the due date as a real date.");
        assertThatThrownBy(() -> taskService.reschedule(admin, id, inDays(4000))).isInstanceOf(TaskRuleException.class);
        assertThatThrownBy(() -> taskService.reschedule(admin, id, inDays(-4000))).isInstanceOf(TaskRuleException.class);
        assertThatThrownBy(() -> taskService.reschedule(admin, id, inDays(3))).hasMessage("That is already the due date.");
        assertThat(fresh(t).getDueDate()).isEqualTo(today.plusDays(3));
    }

    @Test
    void onlySchedulersInScopeMayMoveADueDateAndOnlyWhileTheTaskIsOpen() {
        MaintenanceTask t = scheduled(compressor, tc001, 3);                 // Bay A
        MaintenanceTask elsewhere = scheduled(pump, tc002, 3);               // Bay B
        assertThatThrownBy(() -> taskService.reschedule(tech, t.getId(), inDays(9))).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> taskService.reschedule(supervisor, elsewhere.getId(), inDays(9)))
                .isInstanceOf(TaskNotFoundException.class);
        assertThatThrownBy(() -> taskService.reschedule(admin, foreignTask().getId(), inDays(9)))
                .isInstanceOf(TaskNotFoundException.class);
        completion.complete(supervisor, t.getId(), null);
        assertThatThrownBy(() -> taskService.reschedule(admin, t.getId(), inDays(9)))
                .hasMessage("Only an open task can get a new due date.");
        taskService.cancel(admin, elsewhere.getId());
        assertThatThrownBy(() -> taskService.reschedule(admin, elsewhere.getId(), inDays(9)))
                .hasMessage("Only an open task can get a new due date.");
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void theTaskPageHasADueDateFormForSchedulers() throws Exception {
        MaintenanceTask t = scheduled(compressor, tc001, 3);
        mvc.perform(get("/tasks/" + t.getId())).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"due-date-form\"")));
        mvc.perform(post("/tasks/" + t.getId() + "/due-date").with(csrf()).param("dueDate", inDays(8)))
                .andExpect(redirectedUrl("/tasks/" + t.getId()))
                .andExpect(flash().attribute("message", "Due date changed to " + today.plusDays(8) + "."));
        mvc.perform(post("/tasks/" + t.getId() + "/due-date").with(csrf()).param("dueDate", "nonsense"))
                .andExpect(flash().attribute("error", "Enter the due date as a real date."));
        mvc.perform(post("/tasks/" + t.getId() + "/due-date").with(csrf())).andExpect(flash().attribute("error", "Due date is required."));
        mvc.perform(post("/tasks/999999999/due-date").with(csrf()).param("dueDate", inDays(8))).andExpect(status().isNotFound());
        mvc.perform(post("/tasks/" + t.getId() + "/due-date").param("dueDate", inDays(9))).andExpect(status().isForbidden());
        // A Technician gets neither the form nor the action.
        taskService.assign(supervisor, t.getId(), tech.getId());
        var asTech = user(logins.loadUserByUsername("demo.tech"));
        mvc.perform(get("/tasks/" + t.getId()).with(asTech)).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("due-date-form"))));
        mvc.perform(post("/tasks/" + t.getId() + "/due-date").with(csrf()).with(asTech).param("dueDate", inDays(9)))
                .andExpect(status().isForbidden());
        assertThat(fresh(t).getDueDate()).isEqualTo(today.plusDays(8));
    }
}
