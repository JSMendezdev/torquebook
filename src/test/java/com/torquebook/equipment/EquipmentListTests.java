package com.torquebook.equipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.Role;
import com.torquebook.org.Paging;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.security.test.context.support.WithUserDetails;

/** Part B1: the equipment list. Who sees which rows, paging and search. */
class EquipmentListTests extends EquipmentTestBase {

    private List<String> codes(AppUser user, String q) {
        return service.listVisibleTo(user, q, StatusFilter.CURRENT, 0).getContent().stream()
                .map(Equipment::getEquipmentCode).toList();
    }

    // ---- each role sees exactly the right rows (ordered by name) ----
    @Test
    void administratorSeesAllEquipmentOfOwnBusinessOnly() {
        assertThat(codes(admin, "")).containsExactly("EQ-002", "EQ-004", "EQ-001", "EQ-003");
    }

    @Test
    void departmentManagerSeesOwnDepartmentOnly() {
        assertThat(codes(manager, "")).containsExactly("EQ-004", "EQ-001");
    }

    @Test
    void supervisorSeesOwnWorkCenterOnly() {
        assertThat(codes(supervisor, "")).containsExactly("EQ-001");
    }

    @Test
    void technicianSeesNothingUntilAssignmentExists() {
        Page<Equipment> page = service.listVisibleTo(tech, "", StatusFilter.ALL, 0);
        assertThat(page.getContent()).isEmpty();
        assertThat(page.getTotalElements()).isZero();
        assertThat(service.seesOnlyAssignedEquipment(tech)).isTrue();
        assertThat(service.seesOnlyAssignedEquipment(supervisor)).isFalse();
    }

    @Test
    void usersWithoutTheAssignmentTheirScopeNeedsSeeNothing() {
        AppUser looseManager = new AppUser(demo, "m2", "h", "M2", Role.DEPARTMENT_MANAGER);
        AppUser looseSupervisor = new AppUser(demo, "s2", "h", "S2", Role.WORK_CENTER_SUPERVISOR);
        assertThat(codes(looseManager, "")).isEmpty();
        assertThat(codes(looseSupervisor, "")).isEmpty();
    }

    // ---- never another business ----
    @Test
    void nobodySeesAnotherBusinesssEquipmentEvenBySearching() {
        for (AppUser u : List.of(admin, manager, supervisor, tech)) {
            assertThat(codes(u, "")).doesNotContain("FX-001");
            assertThat(codes(u, "Foreign")).isEmpty();
            assertThat(codes(u, "FX-001")).isEmpty();
        }
    }

    @Test
    void anAdministratorOfAnotherBusinessSeesOnlyTheirOwn() {
        AppUser foreignAdmin = users.findByUsername("foreign.admin").orElseThrow();
        assertThat(service.listVisibleTo(foreignAdmin, "", StatusFilter.CURRENT, 0).getContent())
                .extracting(Equipment::getEquipmentCode).containsExactly("FX-001");
    }

    // ---- search stays in scope ----
    @Test
    void searchMatchesNameOrCodeIgnoringCase() {
        assertThat(codes(admin, "PUMP")).containsExactly("EQ-004");
        assertThat(codes(admin, "eq-00")).hasSize(4);
        assertThat(codes(admin, "  generator ")).containsExactly("EQ-002");
    }

    @Test
    void searchCannotWidenScope() {
        assertThat(codes(manager, "generator")).isEmpty();   // Facilities
        assertThat(codes(manager, "EQ-002")).isEmpty();
        assertThat(codes(supervisor, "pump")).isEmpty();      // Bay B, same department
        assertThat(codes(supervisor, "compressor")).containsExactly("EQ-001");
    }

    @Test
    void percentAndUnderscoreAreMatchedAsOrdinaryText() {
        add(bayA, "Mixer 100% Duty", "MX-1");
        add(bayA, "Press A_B", "PR-1");
        assertThat(codes(admin, "%")).containsExactly("MX-1");
        assertThat(codes(admin, "_")).containsExactly("PR-1");
    }

    // ---- paging stays in scope ----
    private void thirtyMoreInBayB() {
        for (int i = 1; i <= 30; i++) {
            String n = String.format("%02d", i);
            add(bayB, "Zz Test Machine " + n, "ZT-" + n);
        }
    }

    @Test
    void listsComeBackOnePageAtATimeInsideTheUsersScope() {
        thirtyMoreInBayB();
        Page<Equipment> first = service.listVisibleTo(manager, "", StatusFilter.CURRENT, 0);
        Page<Equipment> second = service.listVisibleTo(manager, "", StatusFilter.CURRENT, 1);
        assertThat(first.getTotalElements()).isEqualTo(32);
        assertThat(first.getContent()).hasSize(Paging.PAGE_SIZE);
        assertThat(second.getContent()).hasSize(7);
        assertThat(first.getContent()).doesNotContainAnyElementsOf(second.getContent());
        // every row on every page is in the manager's department
        assertThat(first.getContent()).allMatch(e -> e.getWorkCenter().getDepartment().getName().equals("Shop Floor"));
        assertThat(second.getContent()).allMatch(e -> e.getWorkCenter().getDepartment().getName().equals("Shop Floor"));
        // the supervisor of Bay A still sees only their one machine
        assertThat(service.listVisibleTo(supervisor, "", StatusFilter.CURRENT, 0).getTotalElements()).isEqualTo(1);
        assertThat(service.listVisibleTo(supervisor, "", StatusFilter.CURRENT, 1).getContent()).isEmpty();
    }

    @Test
    void negativePageIsTheFirstPageAndAPagePastTheEndIsEmpty() {
        assertThat(service.listVisibleTo(admin, "", StatusFilter.CURRENT, -4).getContent()).hasSize(4);
        assertThat(service.listVisibleTo(admin, "", StatusFilter.CURRENT, 50).getContent()).isEmpty();
    }

    // ---- the page ----
    @Test
    @WithUserDetails("demo.admin")
    void adminPageListsEveryMachineWithWorkCenterAndDepartment() throws Exception {
        mvc.perform(get("/equipment")).andExpect(status().isOk())
                .andExpect(content().string(containsString("EQ-001")))
                .andExpect(content().string(containsString("Backup Generator")))
                .andExpect(content().string(containsString("Building Systems")))
                .andExpect(content().string(containsString("Facilities")))
                .andExpect(content().string(containsString("(<span>4</span> total)")))
                .andExpect(content().string(not(containsString("Foreign"))));
    }

    @Test
    @WithUserDetails("demo.manager")
    void managerPageShowsOwnDepartmentOnly() throws Exception {
        mvc.perform(get("/equipment")).andExpect(status().isOk())
                .andExpect(content().string(containsString("EQ-001")))
                .andExpect(content().string(containsString("EQ-004")))
                .andExpect(content().string(not(containsString("EQ-002"))))
                .andExpect(content().string(not(containsString("EQ-003"))));
        mvc.perform(get("/equipment").param("q", "generator")).andExpect(status().isOk())
                .andExpect(content().string(containsString("No results.")));
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorPageShowsOwnWorkCenterOnly() throws Exception {
        mvc.perform(get("/equipment")).andExpect(status().isOk())
                .andExpect(content().string(containsString("EQ-001")))
                .andExpect(content().string(not(containsString("EQ-004"))))
                .andExpect(content().string(not(containsString("EQ-002"))));
    }

    @Test
    @WithUserDetails("demo.tech")
    void technicianGetsAFriendlyEmptyPageNotAnError() throws Exception {
        mvc.perform(get("/equipment")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Nothing is assigned to you right now.")))
                .andExpect(content().string(not(containsString("EQ-00"))));
        mvc.perform(get("/equipment").param("q", "EQ-001")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Shop Air Compressor"))));
    }

    @Test
    @WithUserDetails("demo.manager")
    void pageShowsPagerAndKeepsTheSearchInItsLinks() throws Exception {
        thirtyMoreInBayB();
        mvc.perform(get("/equipment").param("q", "zz test")).andExpect(status().isOk())
                .andExpect(content().string(containsString("(<span>30</span> total)")))
                .andExpect(content().string(containsString("/equipment?q=zz%20test&amp;page=1")))
                .andExpect(content().string(not(containsString("EQ-001"))));
        mvc.perform(get("/equipment").param("page", "1")).andExpect(status().isOk())
                .andExpect(content().string(containsString(">Previous</a>")));
    }

    @Test
    @WithUserDetails("demo.admin")
    void oddPageNumbersAndSearchTextAreHandled() throws Exception {
        mvc.perform(get("/equipment").param("page", "-2")).andExpect(status().isOk());
        mvc.perform(get("/equipment").param("page", "abc")).andExpect(status().isBadRequest());
        mvc.perform(get("/equipment").param("q", "<script>alert(1)</script>")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("<script>alert(1)</script>"))));
    }

    @Test
    void anonymousIsSentToLogin() throws Exception {
        mvc.perform(get("/equipment")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
    }
}
