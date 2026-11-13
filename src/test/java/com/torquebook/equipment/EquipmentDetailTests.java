package com.torquebook.equipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.test.context.support.WithUserDetails;

/**
 * Part B2: the equipment detail page. Out of scope is always 404, never 403, so the response
 * does not reveal that a machine exists somewhere the user may not look.
 *
 * compressor = Bay A (Shop Floor), pump = Bay B (Shop Floor), generator = Building Systems
 * (Facilities), foreignLathe = another business.
 */
class EquipmentDetailTests extends EquipmentTestBase {

    private void sees(Equipment e) throws Exception {
        mvc.perform(get("/equipment/" + e.getId())).andExpect(status().isOk())
                .andExpect(content().string(containsString(e.getEquipmentCode())));
    }

    private void gets404(Equipment e) throws Exception {
        mvc.perform(get("/equipment/" + e.getId())).andExpect(status().isNotFound());
    }

    // ---- every role against: same work center, another work center, another department, another business ----
    @Test
    @WithUserDetails("demo.admin")
    void administratorSeesEveryMachineInOwnBusinessButNotAnotherBusinesss() throws Exception {
        sees(compressor);
        sees(pump);
        sees(generator);
        sees(fan);
        gets404(foreignLathe);
    }

    @Test
    @WithUserDetails("demo.manager")
    void departmentManagerSeesOwnDepartmentOnly() throws Exception {
        sees(compressor);      // own department, Bay A
        sees(pump);            // own department, Bay B
        gets404(generator);    // another department
        gets404(fan);
        gets404(foreignLathe); // another business
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorSeesOwnWorkCenterOnly() throws Exception {
        sees(compressor);      // own work center
        gets404(pump);         // another work center, same department
        gets404(generator);    // another department
        gets404(foreignLathe); // another business
    }

    @Test
    @WithUserDetails("demo.tech")
    void technicianGets404ForAllEquipmentForNow() throws Exception {
        gets404(compressor);   // even the machine in their own work center
        gets404(pump);
        gets404(generator);
        gets404(foreignLathe);
    }

    // ---- the same rules at the service, which is what the controller relies on ----
    @Test
    void serviceRefusesOutOfScopeIdsForEveryRole() {
        assertThat(service.requireVisibleTo(admin, generator.getId()).getEquipmentCode()).isEqualTo("EQ-002");
        assertThat(service.requireVisibleTo(manager, pump.getId()).getEquipmentCode()).isEqualTo("EQ-004");
        assertThat(service.requireVisibleTo(supervisor, compressor.getId()).getEquipmentCode()).isEqualTo("EQ-001");
        Object[][] refused = {
            {admin, foreignLathe}, {manager, generator}, {manager, foreignLathe},
            {supervisor, pump}, {supervisor, generator}, {supervisor, foreignLathe},
            {tech, compressor}, {tech, foreignLathe},
        };
        for (Object[] pair : refused) {
            assertThatThrownBy(() -> service.requireVisibleTo((AppUser) pair[0], ((Equipment) pair[1]).getId()))
                    .isInstanceOf(EquipmentNotFoundException.class);
        }
    }

    @Test
    void usersWithoutAnAssignmentGet404() {
        AppUser looseManager = new AppUser(demo, "m2", "h", "M2", Role.DEPARTMENT_MANAGER);
        AppUser looseSupervisor = new AppUser(demo, "s2", "h", "S2", Role.WORK_CENTER_SUPERVISOR);
        assertThatThrownBy(() -> service.requireVisibleTo(looseManager, compressor.getId()))
                .isInstanceOf(EquipmentNotFoundException.class);
        assertThatThrownBy(() -> service.requireVisibleTo(looseSupervisor, compressor.getId()))
                .isInstanceOf(EquipmentNotFoundException.class);
        assertThatThrownBy(() -> service.requireVisibleTo(admin, null))
                .isInstanceOf(EquipmentNotFoundException.class);
    }

    // ---- ids that are not real ids ----
    @ParameterizedTest
    @ValueSource(strings = {"/equipment/abc", "/equipment/1abc", "/equipment/-1", "/equipment/1.5",
            "/equipment/999999999", "/equipment/99999999999999999999999"})
    @WithUserDetails("demo.admin")
    void nonNumericUnknownAndHugeIdsAre404NotAServerError(String url) throws Exception {
        mvc.perform(get(url)).andExpect(status().isNotFound());
    }

    @Test
    @WithUserDetails("demo.admin")
    void sqlLookingIdsAreClientErrorsNeverServerErrors() throws Exception {
        // As a browser sends it: "' OR 1=1" percent-encoded once. Not digits, so 404.
        mvc.perform(get(java.net.URI.create("/equipment/%27%20OR%201=1"))).andExpect(status().isNotFound());
        // Double-encoded ("%2527"): Spring Security's firewall rejects it with 400 before our code runs.
        mvc.perform(get(java.net.URI.create("/equipment/%2527%2520OR"))).andExpect(status().is4xxClientError());
    }

    // ---- content and links ----
    @Test
    @WithUserDetails("demo.admin")
    void detailShowsFieldsWorkCenterAndDepartment() throws Exception {
        mvc.perform(get("/equipment/" + compressor.getId())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Shop Air Compressor")))
                .andExpect(content().string(containsString("EQ-001")))
                .andExpect(content().string(containsString("AC-200")))
                .andExpect(content().string(containsString("DEMO-SN-0001")))
                .andExpect(content().string(containsString("Fictional Demo Manufacturing")))
                .andExpect(content().string(containsString("Bay A")))
                .andExpect(content().string(containsString("Shop Floor")))
                .andExpect(content().string(containsString("Active")));
    }

    @Test
    @WithUserDetails("demo.admin")
    void eachListRowLinksToItsDetailPage() throws Exception {
        mvc.perform(get("/equipment")).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/equipment/" + compressor.getId() + "\"")))
                .andExpect(content().string(containsString("href=\"/equipment/" + generator.getId() + "\"")));
    }

    @Test
    void anonymousIsSentToLogin() throws Exception {
        mvc.perform(get("/equipment/" + compressor.getId()))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
    }
}
