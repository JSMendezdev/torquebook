package com.torquebook.history;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.MaintenanceRecord;
import com.torquebook.domain.MaintenanceRecordRepository;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.equipment.EquipmentInput;
import com.torquebook.tasks.CompletionService;
import com.torquebook.tasks.TaskTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Step 10: the history of one machine, GET /equipment/{id}/history.
 *
 * Records: on the compressor (Bay A) one by demo.tech (TC-001) and one by the supervisor
 * (TC-002); on the pump (Bay B) one by the admin; one in another business.
 */
class EquipmentHistoryPageTests extends TaskTestBase {

    @Autowired CompletionService completion;
    @Autowired MaintenanceRecordRepository records;
    @Autowired HistoryService history;
    @Autowired UserDetailsService accounts;

    MaintenanceRecord byTech, bySupervisor, onPump;

    @BeforeEach
    void someHistory() {
        MaintenanceTask t1 = scheduled(compressor, tc001, -2);
        MaintenanceTask t2 = scheduled(compressor, tc002, 3);
        MaintenanceTask t3 = scheduled(pump, tc004, 1);
        taskService.assign(admin, t1.getId(), tech.getId());
        byTech = completion.complete(tech, t1.getId(), "Drained the tank.");
        bySupervisor = completion.complete(supervisor, t2.getId(), null);
        onPump = completion.complete(admin, t3.getId(), null);
        MaintenanceTask x = foreignTask();
        records.saveAndFlush(new MaintenanceRecord(x, foreignAdmin, java.time.Instant.now(), "foreign"));
    }

    private ResultActions as(String username, String url) throws Exception {
        return mvc.perform(get(url).with(user(accounts.loadUserByUsername(username))));
    }

    private String url(com.torquebook.domain.Equipment machine) {
        return "/equipment/" + machine.getId() + "/history";
    }

    @Test
    void thePageListsOnlyThatMachinesRecords() throws Exception {
        as("demo.admin", url(compressor)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Maintenance history: <span>EQ-001 Shop Air Compressor</span>")))
                .andExpect(content().string(containsString("<span>2</span> total")))
                .andExpect(content().string(containsString("href=\"/history/" + byTech.getId() + "\"")))
                .andExpect(content().string(containsString("href=\"/history/" + bySupervisor.getId() + "\"")))
                .andExpect(content().string(not(containsString("EQ-004"))))
                .andExpect(content().string(containsString("href=\"/equipment/" + compressor.getId() + "\"")));
        as("demo.admin", url(pump)).andExpect(content().string(containsString("<span>1</span> total")));
        as("demo.admin", url(generator)).andExpect(status().isOk())
                .andExpect(content().string(containsString("No records found.")));
    }

    @Test
    void theMachinePageLinksToItsHistory() throws Exception {
        as("demo.supervisor", "/equipment/" + compressor.getId()).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/equipment/" + compressor.getId() + "/history\"")));
    }

    @Test
    void aMachineOutsideTheUsersScopeIs404ExactlyLikeItsOwnPage() throws Exception {
        as("demo.manager", url(generator)).andExpect(status().isNotFound());      // another department
        as("demo.supervisor", url(pump)).andExpect(status().isNotFound());        // another work center
        as("demo.admin", url(foreignLathe)).andExpect(status().isNotFound());     // another business
        as("demo.admin", "/equipment/999999999/history").andExpect(status().isNotFound());
        as("demo.admin", "/equipment/abc/history").andExpect(status().isNotFound());
        as("demo.manager", url(compressor)).andExpect(status().isOk());
        as("demo.manager", url(pump)).andExpect(status().isOk());
    }

    @Test
    void aTechnicianSeesOnlyTheirOwnWorkOnAMachineTheyMaySee() throws Exception {
        // No open task on the compressor is assigned to demo.tech now, so the machine is hidden.
        as("demo.tech", url(compressor)).andExpect(status().isNotFound());
        MaintenanceTask open = scheduled(compressor, tc003, 4);
        taskService.assign(supervisor, open.getId(), tech.getId());
        as("demo.tech", url(compressor)).andExpect(status().isOk())
                .andExpect(content().string(containsString("You see only the maintenance you completed yourself.")))
                .andExpect(content().string(containsString("<span>1</span> total")))
                .andExpect(content().string(containsString("href=\"/history/" + byTech.getId() + "\"")))
                .andExpect(content().string(not(containsString("href=\"/history/" + bySupervisor.getId() + "\""))));
    }

    @Test
    void afterAMachineMovesTheNewSupervisorSeesTheMachineButNotItsOldRecords() throws Exception {
        cancelNextTasks();   // a machine with open tasks cannot move
        service.update(admin, compressor.getId(), bayB.getId(),
                new EquipmentInput(compressor.getName(), compressor.getEquipmentCode(), null, null, null), "ACTIVE");
        em.flush();
        em.clear();
        var supervisorB = users.save(new com.torquebook.domain.AppUser(demo, "sup.b", "h", "Sasha BayB",
                com.torquebook.domain.Role.WORK_CENTER_SUPERVISOR, bayB.getDepartment(), bayB));
        assertThat(history.listForEquipment(supervisorB, compressor, "", "", "", 0).getTotalElements()).isZero();
        assertThat(history.listForEquipment(manager, compressor, "", "", "", 0).getTotalElements()).isEqualTo(2);
        // The old supervisor keeps the records in the main list but can no longer open the machine.
        as("demo.supervisor", url(compressor)).andExpect(status().isNotFound());
        as("demo.supervisor", "/history").andExpect(content().string(containsString("<span>2</span> total")));
    }

    @Test
    void searchDatesAndClearStayOnTheMachinesPage() throws Exception {
        String path = url(compressor);
        as("demo.admin", path + "?q=tc-002").andExpect(status().isOk())
                .andExpect(content().string(containsString("<span>1</span> total")))
                .andExpect(content().string(containsString("href=\"" + path + "\">Clear")))
                .andExpect(content().string(containsString("action=\"" + path + "\"")));
        as("demo.admin", path + "?from=2000-01-01&to=2000-01-02")
                .andExpect(content().string(containsString("No records found.")));
        as("demo.admin", path + "?from=2026-02-30").andExpect(status().isOk())
                .andExpect(content().string(containsString("Enter the From date as a real date.")));
        as("demo.admin", path + "?q=%25").andExpect(content().string(containsString("No records found.")));
    }

    @Test
    void theMainListIsUnchangedByTheMachineFilter() throws Exception {
        as("demo.admin", "/history").andExpect(content().string(containsString("<span>3</span> total")))
                .andExpect(content().string(not(containsString("id=\"machine-history-title\""))));
    }

    @Test
    void retiredEquipmentKeepsAReadableHistory() throws Exception {
        service.retire(admin, compressor.getId());
        em.flush();
        em.clear();
        as("demo.admin", url(compressor)).andExpect(status().isOk())
                .andExpect(content().string(containsString("<span>2</span> total")));
    }

    @Test
    void thePageIsReadOnlyAndNeedsALogin() throws Exception {
        mvc.perform(post(url(compressor)).with(csrf()).with(user(accounts.loadUserByUsername("demo.admin"))))
                .andExpect(status().isMethodNotAllowed());
        mvc.perform(get(url(compressor))).andExpect(redirectedUrl("/login"));
    }
}
