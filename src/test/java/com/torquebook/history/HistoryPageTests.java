package com.torquebook.history;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.MaintenanceRecord;
import com.torquebook.domain.MaintenanceRecordRepository;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.Role;
import com.torquebook.equipment.EquipmentInput;
import com.torquebook.tasks.CompletionService;
import com.torquebook.tasks.TaskTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Part 8B: the history list and record pages through the web layer, for all four roles.
 *
 * Records: rA (compressor, Bay A, done by demo.tech, with notes), rA2 (compressor, Bay A, done
 * by the supervisor), rB (pump, Bay B, done by techB), rF (generator, Facilities, done by the
 * admin), rX (another business).
 */
class HistoryPageTests extends TaskTestBase {

    @Autowired CompletionService completion;
    @Autowired MaintenanceRecordRepository records;
    @Autowired UserDetailsService accounts;

    AppUser techB;
    MaintenanceTask tA, tA2, tB, tF;
    MaintenanceRecord rA, rA2, rB, rF, rX;

    @BeforeEach
    void someHistory() {
        techB = users.save(new AppUser(demo, "tech.b", "h", "Blake BayB", Role.TECHNICIAN, bayB.getDepartment(), bayB));
        tA = scheduled(compressor, tc001, -2);
        tA2 = scheduled(compressor, tc002, 3);
        tB = scheduled(pump, tc004, -1);
        tF = scheduled(generator, tc002, 5);
        taskService.assign(admin, tA.getId(), tech.getId());
        taskService.assign(admin, tB.getId(), techB.getId());
        rA = completion.complete(tech, tA.getId(), "Replaced the belt.\nChecked pressure.");
        rA2 = completion.complete(supervisor, tA2.getId(), null);
        rB = completion.complete(techB, tB.getId(), "<b>bold?</b>");
        rF = completion.complete(admin, tF.getId(), "Corrected by the administrator.");
        MaintenanceTask x = foreignTask();
        rX = records.saveAndFlush(new MaintenanceRecord(x, foreignAdmin, java.time.Instant.now(), "foreign"));
    }

    private ResultActions as(String username, String url) throws Exception {
        return mvc.perform(get(url).with(user(accounts.loadUserByUsername(username))));
    }

    private void opens(String username, MaintenanceRecord... rs) throws Exception {
        for (MaintenanceRecord r : rs) {
            as(username, "/history/" + r.getId()).andExpect(status().isOk());
        }
    }

    private void gets404(String username, MaintenanceRecord... rs) throws Exception {
        for (MaintenanceRecord r : rs) {
            as(username, "/history/" + r.getId()).andExpect(status().isNotFound());
        }
    }

    // ================= the list, per role =================

    @Test
    void administratorListsEveryRecordOfOwnBusiness() throws Exception {
        as("demo.admin", "/history").andExpect(status().isOk())
                .andExpect(content().string(containsString("EQ-001 Shop Air Compressor")))
                .andExpect(content().string(containsString("EQ-004 Hydraulic Pump")))
                .andExpect(content().string(containsString("EQ-002 Backup Generator")))
                .andExpect(content().string(containsString("Taylor Technician")))
                .andExpect(content().string(containsString("Alex Admin")))
                .andExpect(content().string(containsString("(rev " + tc001.getRevision() + ")")))
                .andExpect(content().string(containsString("<span>4</span> total")))
                .andExpect(content().string(containsString("href=\"/history/" + rA.getId() + "\"")))
                .andExpect(content().string(not(containsString("FX-001"))))
                .andExpect(content().string(not(containsString("Foreign"))));
        opens("demo.admin", rA, rA2, rB, rF);
        gets404("demo.admin", rX);
    }

    @Test
    void managerListsOwnDepartmentOnly() throws Exception {
        as("demo.manager", "/history").andExpect(status().isOk())
                .andExpect(content().string(containsString("<span>3</span> total")))
                .andExpect(content().string(containsString("EQ-004 Hydraulic Pump")))
                .andExpect(content().string(not(containsString("EQ-002"))));
        opens("demo.manager", rA, rB);
        gets404("demo.manager", rF, rX);
    }

    @Test
    void supervisorListsOwnWorkCenterOnly() throws Exception {
        as("demo.supervisor", "/history").andExpect(status().isOk())
                .andExpect(content().string(containsString("<span>2</span> total")))
                .andExpect(content().string(containsString("Taylor Technician")))
                .andExpect(content().string(not(containsString("EQ-004"))))
                .andExpect(content().string(not(containsString("EQ-002"))));
        opens("demo.supervisor", rA, rA2);
        gets404("demo.supervisor", rB, rF, rX);
    }

    @Test
    void technicianListsOnlyOwnWork() throws Exception {
        as("demo.tech", "/history").andExpect(status().isOk())
                .andExpect(content().string(containsString("You see only the maintenance you completed yourself.")))
                .andExpect(content().string(containsString("<span>1</span> total")))
                .andExpect(content().string(containsString("TC-001")))
                .andExpect(content().string(not(containsString("TC-002"))))   // same machine, done by the supervisor
                .andExpect(content().string(not(containsString("EQ-004"))));
        opens("demo.tech", rA);
        gets404("demo.tech", rA2, rB, rF, rX);
    }

    @Test
    void aTechnicianWithNoCompletedWorkSeesAFriendlyEmptyList() throws Exception {
        as("demo.tech.bayb", "/history").andExpect(status().isOk())
                .andExpect(content().string(containsString("No records found.")));
    }

    // ================= one record =================

    @Test
    void theRecordPageShowsWhoWhenWhereWhichCardAndTheNotes() throws Exception {
        as("demo.supervisor", "/history/" + rA.getId()).andExpect(status().isOk())
                .andExpect(content().string(containsString("EQ-001 Shop Air Compressor")))
                .andExpect(content().string(containsString("Bay A (Shop Floor)")))
                .andExpect(content().string(containsString("TC-001 " + tc001.getTitle() + ", revision " + tc001.getRevision())))
                .andExpect(content().string(containsString("Taylor Technician")))
                .andExpect(content().string(containsString("Replaced the belt.\nChecked pressure.")))
                .andExpect(content().string(containsString("cannot be changed")))
                .andExpect(content().string(containsString("href=\"/tasks/" + tA.getId() + "\"")))
                .andExpect(content().string(not(containsString("<form id"))));   // nothing to submit
        as("demo.supervisor", "/history/" + rA2.getId())
                .andExpect(content().string(containsString("(none)")));
    }

    @Test
    void notesAreEscaped() throws Exception {
        as("demo.admin", "/history/" + rB.getId())
                .andExpect(content().string(containsString("&lt;b&gt;bold?&lt;/b&gt;")))
                .andExpect(content().string(not(containsString("<b>bold?</b>"))));
    }

    @Test
    void theTaskLinkShowsOnlyWhenTheTaskPageWouldOpen() throws Exception {
        // The task was assigned to demo.tech, so its page opens for them and the link is shown.
        as("demo.tech", "/history/" + rA.getId()).andExpect(content().string(containsString("id=\"task-link\"")));
        // After the compressor moves to Bay B, the Bay A supervisor still sees the record but
        // can no longer open the task, which follows the machine.
        cancelNextTasks();
        service.update(admin, compressor.getId(), bayB.getId(),
                new EquipmentInput(compressor.getName(), compressor.getEquipmentCode(), null, null, null), "ACTIVE");
        em.flush();
        em.clear();
        as("demo.supervisor", "/history/" + rA.getId()).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("id=\"task-link\""))));
        as("demo.supervisor", "/tasks/" + tA.getId()).andExpect(status().isNotFound());
    }

    @Test
    void theTaskPageLinksToTheRecordOnlyWhenTheHistoryWouldOpen() throws Exception {
        as("demo.supervisor", "/tasks/" + tA.getId())
                .andExpect(content().string(containsString("href=\"/history/" + rA.getId() + "\"")));
        // A task assigned to demo.tech but completed by the supervisor: the technician may read
        // the task, but the record is not theirs, so the task page offers no history link.
        MaintenanceTask t = scheduled(compressor, tc003, 1);
        taskService.assign(admin, t.getId(), tech.getId());
        MaintenanceRecord bySupervisor = completion.complete(supervisor, t.getId(), null);
        as("demo.tech", "/tasks/" + t.getId()).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("id=\"record-link\""))));
        as("demo.tech", "/history/" + bySupervisor.getId()).andExpect(status().isNotFound());
    }

    @Test
    void badIdsAreNotFound() throws Exception {
        as("demo.admin", "/history/abc").andExpect(status().isNotFound());
        as("demo.admin", "/history/999999999").andExpect(status().isNotFound());
        as("demo.admin", "/history/-1").andExpect(status().isNotFound());
        as("demo.admin", "/history/1234567890123456789012").andExpect(status().isNotFound());
    }

    // ================= search, dates and paging in the page =================

    @Test
    @WithUserDetails("demo.admin")
    void searchAndDatesNarrowTheListAndAreShownBack() throws Exception {
        String today = taskService.today().toString();
        mvc.perform(get("/history").param("q", "hydraulic")).andExpect(status().isOk())
                .andExpect(content().string(containsString("<span>1</span> total")))
                .andExpect(content().string(containsString("value=\"hydraulic\"")))
                .andExpect(content().string(containsString("href=\"/history\">Clear")));
        mvc.perform(get("/history").param("from", today).param("to", today))
                .andExpect(content().string(containsString("<span>4</span> total")))
                .andExpect(content().string(containsString("value=\"" + today + "\"")));
        mvc.perform(get("/history").param("from", "2000-01-01").param("to", "2000-01-02"))
                .andExpect(content().string(containsString("No records found.")));
        mvc.perform(get("/history").param("q", "%"))
                .andExpect(content().string(containsString("No records found.")));
    }

    @Test
    @WithUserDetails("demo.admin")
    void badDatesShowAMessageNotAnError() throws Exception {
        mvc.perform(get("/history").param("from", "2026-02-30")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Enter the From date as a real date.")))
                .andExpect(content().string(not(containsString("No records found."))));
        mvc.perform(get("/history").param("from", "2026-10-05").param("to", "2026-10-01")).andExpect(status().isOk())
                .andExpect(content().string(containsString("The From date must be on or before the To date.")));
        mvc.perform(get("/history").param("to", "\"><script>alert(1)</script>")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("<script>alert(1)</script>"))));
        mvc.perform(get("/history").param("page", "abc")).andExpect(status().isBadRequest());
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void pagingLinksKeepTheFilter() throws Exception {
        for (int i = 0; i < 30; i++) {
            MaintenanceTask t = scheduled(compressor, tc004, 1);
            completion.complete(supervisor, t.getId(), null);
            cancelNextTasks();   // so the same card can be scheduled again in the next round
        }
        mvc.perform(get("/history").param("q", "eq-001")).andExpect(status().isOk())
                .andExpect(content().string(containsString("<span>32</span> total")))
                .andExpect(content().string(containsString("href=\"/history?q=eq-001&amp;from=&amp;to=&amp;page=1\"")));
        mvc.perform(get("/history").param("q", "eq-001").param("page", "1"))
                .andExpect(content().string(containsString("Page <span>2</span>")));
    }

    // ================= read-only, header, dashboard, anonymous =================

    @Test
    @WithUserDetails("demo.admin")
    void thereIsNoWayToChangeOrDeleteARecord() throws Exception {
        String url = "/history/" + rA.getId();
        mvc.perform(post(url).with(csrf()).param("notes", "changed")).andExpect(status().isMethodNotAllowed());
        mvc.perform(put(url).with(csrf()).param("notes", "changed")).andExpect(status().isMethodNotAllowed());
        mvc.perform(delete(url).with(csrf())).andExpect(status().isMethodNotAllowed());
        mvc.perform(post(url + "/edit").with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post(url + "/delete").with(csrf())).andExpect(status().isNotFound());
        assertThat(records.findByIdAndBusiness(rA.getId(), demo).orElseThrow().getNotes())
                .isEqualTo("Replaced the belt.\nChecked pressure.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"demo.admin", "demo.manager", "demo.supervisor", "demo.tech"})
    void everyRoleHasAHistoryLinkInTheHeader(String username) throws Exception {
        as(username, "/dashboard").andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/history\"")));
    }

    @Test
    void dashboardRowsLinkToTheirRecords() throws Exception {
        as("demo.supervisor", "/dashboard")
                .andExpect(content().string(containsString("href=\"/history/" + rA.getId() + "\"")))
                .andExpect(content().string(containsString("href=\"/history/" + rA2.getId() + "\"")))
                .andExpect(content().string(not(containsString("href=\"/history/" + rB.getId() + "\""))));
    }

    @Test
    void anonymousIsSentToLogin() throws Exception {
        mvc.perform(get("/history")).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/history/" + rA.getId())).andExpect(redirectedUrl("/login"));
    }
}
