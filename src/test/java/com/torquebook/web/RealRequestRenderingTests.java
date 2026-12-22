package com.torquebook.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.EquipmentRepository;
import com.torquebook.domain.MaintenanceTaskRepository;
import com.torquebook.domain.TaskCardRepository;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Renders every page the way a real browser request does: with NO surrounding transaction.
 *
 * Most page tests are @Transactional so their data is rolled back. That keeps a database
 * session open for the whole test, which hides one kind of bug: a page reading data that was
 * not fetched by its query (a LazyInitializationException, seen by the user as a 500 error).
 * The real application closes the session before the page is drawn
 * (spring.jpa.open-in-view=false), so this class does the same. It only reads seeded data.
 */
@SpringBootTest
@AutoConfigureMockMvc
class RealRequestRenderingTests {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired EquipmentRepository equipment;
    @Autowired TaskCardRepository cards;
    @Autowired MaintenanceTaskRepository tasks;
    @Autowired com.torquebook.tasks.MaintenanceTaskService taskService;
    @Autowired org.springframework.security.core.userdetails.UserDetailsService accounts;
    @Autowired com.torquebook.tasks.CompletionService completion;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    private List<String> everyPage(String equipmentCodeKey) {
        AppUser admin = users.findByUsername("demo.admin").orElseThrow();
        Long machine = equipment.findByBusinessAndCodeKey(admin.getBusiness(), equipmentCodeKey).orElseThrow().getId();
        Long card = cards.findByBusinessAndCodeKey(admin.getBusiness(), "tc-001").orElseThrow().getId();
        Long task = tasks.findAll().stream()
                .filter(t -> t.getEquipment().getId().equals(machine)).findFirst().orElseThrow().getId();
        List<String> urls = new ArrayList<>(List.of(
                "/dashboard", "/org", "/org/departments", "/org/work-centers", "/org/people",
                "/equipment", "/equipment?show=all&q=eq", "/equipment/" + machine,
                "/equipment/" + machine + "/history",
                "/task-cards", "/task-cards/" + card,
                "/tasks", "/tasks?show=all&q=eq", "/tasks/" + task, "/tasks/mine",
                "/calculator", "/calculator?mode=DEGREES&page=1", "/calculator/torque",
                "/calculator/graph", "/calculator/graph?fn=sin(x)*x&from=-5&to=5"));
        return urls;
    }

    private void allRender(List<String> urls) throws Exception {
        for (String url : urls) {
            try {
                mvc.perform(get(url)).andExpect(status().isOk());
            } catch (Exception | AssertionError e) {
                throw new AssertionError("Page " + url + " did not render: " + e, e);
            }
        }
    }

    @Test
    @WithUserDetails("demo.admin")
    void everyPageRendersForTheAdministrator() throws Exception {
        List<String> urls = everyPage("eq-002");
        Long machine = Long.valueOf(urls.get(7).substring("/equipment/".length()));   // urls.get(7) is "/equipment/{id}"
        Long supervisorId = users.findByUsername("demo.supervisor").orElseThrow().getId();
        Long adminId = users.findByUsername("demo.admin").orElseThrow().getId();
        urls.addAll(List.of("/task-cards/new", "/task-cards/" + urls.get(10).substring("/task-cards/".length()) + "/edit"));
        urls.addAll(List.of("/admin/users/import", "/admin/audit", "/admin/audit?q=demo&action=LOGIN", "/admin/users", "/admin/users?q=demo", "/admin/users/new",
                "/admin/users/" + supervisorId + "/edit", "/admin/users/" + adminId + "/edit", "/account/password"));
        urls.addAll(List.of("/equipment/new", "/equipment/" + machine + "/edit",
                "/tasks/new?equipmentId=" + machine));
        allRender(urls);
    }

    @Test
    @WithUserDetails("demo.manager")
    void everyPageRendersForTheDepartmentManager() throws Exception {
        List<String> urls = everyPage("eq-004");   // Bay B, in the manager's department
        Long machine = Long.valueOf(urls.get(7).substring("/equipment/".length()));   // urls.get(7) is "/equipment/{id}"
        urls.addAll(List.of("/equipment/new", "/equipment/" + machine + "/edit", "/tasks/new?equipmentId=" + machine));
        allRender(urls);
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void everyPageRendersForTheSupervisor() throws Exception {
        List<String> urls = everyPage("eq-001");   // Bay A, the supervisor's work center
        Long machine = Long.valueOf(urls.get(7).substring("/equipment/".length()));   // urls.get(7) is "/equipment/{id}"
        urls.add("/tasks/new?equipmentId=" + machine);
        allRender(urls);
    }

    @Test
    @WithUserDetails("demo.tech")
    void everyPageATechnicianMayOpenRenders() throws Exception {
        AppUser admin = users.findByUsername("demo.admin").orElseThrow();
        Long card = cards.findByBusinessAndCodeKey(admin.getBusiness(), "tc-001").orElseThrow().getId();
        allRender(List.of("/dashboard", "/equipment", "/tasks", "/task-cards", "/task-cards/" + card, "/calculator", "/calculator/torque",
                "/calculator/graph?fn=1/x"));
    }

    /**
     * Step 6 pages with a task that IS assigned, so the assignee and the assigner are read by
     * the templates. This test changes seeded data for real (no rollback), so it puts it back
     * in the finally block.
     */
    @Test
    void assignmentPagesRenderForEveryRoleWithAnAssignedTask() throws Exception {
        AppUser admin = users.findByUsername("demo.admin").orElseThrow();
        AppUser tech = users.findByUsername("demo.tech").orElseThrow();
        Long machine = equipment.findByBusinessAndCodeKey(admin.getBusiness(), "eq-001").orElseThrow().getId();
        Long task = tasks.findAll().stream()
                .filter(t -> t.getEquipment().getId().equals(machine) && t.isOpen()).findFirst().orElseThrow().getId();
        AppUser supervisor = users.findByUsername("demo.supervisor").orElseThrow();
        taskService.assign(supervisor, task, tech.getId());
        try {
            for (String who : List.of("demo.admin", "demo.manager", "demo.supervisor")) {
                for (String url : List.of("/tasks", "/tasks/mine", "/tasks/" + task, "/tasks/" + task + "/assign",
                        "/equipment/" + machine)) {
                    renderAs(who, url);
                }
            }
            for (String url : List.of("/dashboard", "/tasks", "/tasks/mine", "/tasks?show=all&q=eq", "/tasks/" + task,
                    "/equipment", "/equipment/" + machine, "/task-cards")) {
                renderAs("demo.tech", url);
            }
        } finally {
            taskService.unassign(supervisor, task);
        }
    }

    /**
     * Step 7 pages: the completion form for each role that may use it, then the task page
     * with its completion record, the completed-tasks list and the dashboard for every role.
     * This test saves real rows (no rollback), so it removes them itself in the finally
     * block with plain SQL; the application has no way to delete a completion record.
     */
    @Test
    void completionPagesRenderForEveryRole() throws Exception {
        AppUser admin = users.findByUsername("demo.admin").orElseThrow();
        AppUser tech = users.findByUsername("demo.tech").orElseThrow();
        AppUser supervisor = users.findByUsername("demo.supervisor").orElseThrow();
        Long machine = equipment.findByBusinessAndCodeKey(admin.getBusiness(), "eq-001").orElseThrow().getId();
        Long card = cards.findByBusinessAndCodeKey(admin.getBusiness(), "tc-002").orElseThrow().getId();
        Long task = taskService.schedule(admin, machine, card, taskService.today().plusDays(3).toString()).getId();
        try {
            taskService.assign(supervisor, task, tech.getId());
            for (String who : List.of("demo.admin", "demo.supervisor", "demo.tech")) {
                renderAs(who, "/tasks/" + task + "/complete");
            }
            Long record = completion.complete(tech, task, "Checked and cleaned.\nNo faults found.").getId();
            // Step 8: the record page, for every role whose history scope includes it
            // (the Department Manager through the department, the others directly).
            for (String who : List.of("demo.admin", "demo.manager", "demo.supervisor", "demo.tech")) {
                renderAs(who, "/history/" + record);
            }
            for (String who : List.of("demo.admin", "demo.manager", "demo.supervisor", "demo.tech")) {
                for (String url : List.of("/tasks/" + task, "/tasks?show=completed", "/tasks/mine?show=completed", "/dashboard",
                        "/history", "/history?q=eq&from=2000-01-01&to=2999-12-31", "/history?from=bad")) {
                    renderAs(who, url);
                }
            }
            // Step 11: the task that was scheduled automatically, which links back to this one.
            Long next = tasks.findByGeneratedFromAndBusiness(tasks.findById(task).orElseThrow(), admin.getBusiness())
                    .orElseThrow().getId();
            for (String who : List.of("demo.admin", "demo.manager", "demo.supervisor")) {
                renderAs(who, "/tasks/" + next);
            }
            // Step 10: the machine's own history, for the roles that may open the machine.
            for (String who : List.of("demo.admin", "demo.manager", "demo.supervisor")) {
                for (String url : List.of("/equipment/" + machine + "/history", "/equipment/" + machine + "/history?q=tc")) {
                    renderAs(who, url);
                }
            }
        } finally {
            jdbc.update("DELETE FROM maintenance_task WHERE generated_from_task_id = ?", task);
            jdbc.update("DELETE FROM maintenance_record WHERE maintenance_task_id = ?", task);
            jdbc.update("DELETE FROM maintenance_task WHERE id = ?", task);
        }
    }

    private void renderAs(String username, String url) throws Exception {
        try {
            mvc.perform(get(url).with(user(accounts.loadUserByUsername(username)))).andExpect(status().isOk());
        } catch (Exception | AssertionError e) {
            throw new AssertionError("Page " + url + " did not render for " + username + ": " + e, e);
        }
    }
}
