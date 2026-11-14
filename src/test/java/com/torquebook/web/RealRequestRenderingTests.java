package com.torquebook.web;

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

    private List<String> everyPage(String equipmentCodeKey) {
        AppUser admin = users.findByUsername("demo.admin").orElseThrow();
        Long machine = equipment.findByBusinessAndCodeKey(admin.getBusiness(), equipmentCodeKey).orElseThrow().getId();
        Long card = cards.findByBusinessAndCodeKey(admin.getBusiness(), "tc-001").orElseThrow().getId();
        Long task = tasks.findAll().stream()
                .filter(t -> t.getEquipment().getId().equals(machine)).findFirst().orElseThrow().getId();
        List<String> urls = new ArrayList<>(List.of(
                "/dashboard", "/org", "/org/departments", "/org/work-centers", "/org/people",
                "/equipment", "/equipment?show=all&q=eq", "/equipment/" + machine,
                "/task-cards", "/task-cards/" + card,
                "/tasks", "/tasks?show=all&q=eq", "/tasks/" + task));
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
        Long machine = Long.valueOf(urls.get(7).substring("/equipment/".length()));
        urls.addAll(List.of("/admin/placeholder", "/equipment/new", "/equipment/" + machine + "/edit",
                "/tasks/new?equipmentId=" + machine));
        allRender(urls);
    }

    @Test
    @WithUserDetails("demo.manager")
    void everyPageRendersForTheDepartmentManager() throws Exception {
        List<String> urls = everyPage("eq-004");   // Bay B, in the manager's department
        Long machine = Long.valueOf(urls.get(7).substring("/equipment/".length()));
        urls.addAll(List.of("/equipment/new", "/equipment/" + machine + "/edit", "/tasks/new?equipmentId=" + machine));
        allRender(urls);
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void everyPageRendersForTheSupervisor() throws Exception {
        List<String> urls = everyPage("eq-001");   // Bay A, the supervisor's work center
        Long machine = Long.valueOf(urls.get(7).substring("/equipment/".length()));
        urls.add("/tasks/new?equipmentId=" + machine);
        allRender(urls);
    }

    @Test
    @WithUserDetails("demo.tech")
    void everyPageATechnicianMayOpenRenders() throws Exception {
        AppUser admin = users.findByUsername("demo.admin").orElseThrow();
        Long card = cards.findByBusinessAndCodeKey(admin.getBusiness(), "tc-001").orElseThrow().getId();
        allRender(List.of("/dashboard", "/equipment", "/tasks", "/task-cards", "/task-cards/" + card));
    }
}
