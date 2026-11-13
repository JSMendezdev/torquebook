package com.torquebook.equipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import com.torquebook.domain.EquipmentStatus;
import com.torquebook.domain.WorkCenter;
import com.torquebook.org.DuplicateNameException;
import com.torquebook.org.InvalidNameException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Part C2: editing and moving equipment. Both the machine's current work center and the newly
 * submitted work center are checked. compressor = Bay A, pump = Bay B (both Shop Floor),
 * generator = Building Systems (Facilities), foreignLathe = another business.
 */
class EquipmentEditTests extends EquipmentTestBase {

    @Autowired EntityManager em;

    private static EquipmentInput same(Equipment e) {
        return new EquipmentInput(e.getName(), e.getEquipmentCode(), e.getManufacturer(), e.getModel(), e.getSerialNumber());
    }

    /** Reads the machine again from the database, ignoring anything cached in memory. */
    private Equipment fresh(Equipment e) {
        em.flush();
        em.clear();
        return equipment.findById(e.getId()).orElseThrow();
    }

    private Equipment retired(Equipment e) {
        e.retire();
        equipment.saveAndFlush(e);
        return e;
    }

    // ================= the service itself =================

    @Test
    void administratorEditsEveryFieldAndMovesAcrossDepartments() {
        service.update(admin, compressor.getId(), building.getId(),
                new EquipmentInput("  Big Compressor ", " AC-NEW ", " Maker ", "  ", " SN-9 "), "OUT_OF_SERVICE");
        Equipment e = fresh(compressor);
        assertThat(e.getName()).isEqualTo("Big Compressor");
        assertThat(e.getEquipmentCode()).isEqualTo("AC-NEW");
        assertThat(e.getManufacturer()).isEqualTo("Maker");
        assertThat(e.getModel()).isNull();
        assertThat(e.getSerialNumber()).isEqualTo("SN-9");
        assertThat(e.getStatus()).isEqualTo(EquipmentStatus.OUT_OF_SERVICE);
        assertThat(e.getWorkCenter().getName()).isEqualTo("Building Systems");
    }

    @Test
    void departmentManagerEditsAndMovesInsideOwnDepartment() {
        service.update(manager, compressor.getId(), bayB.getId(),
                new EquipmentInput("Compressor Two", "EQ-001", null, "AC-200", null), "ACTIVE");
        Equipment e = fresh(compressor);
        assertThat(e.getName()).isEqualTo("Compressor Two");
        assertThat(e.getWorkCenter().getName()).isEqualTo("Bay B");
    }

    @Test
    void managerCannotEditAMachineWhoseCurrentWorkCenterIsOutOfScope() {
        // even when the target they submit IS in their own department
        assertThatThrownBy(() -> service.update(manager, generator.getId(), bayA.getId(), same(generator), "ACTIVE"))
                .isInstanceOf(EquipmentNotFoundException.class);
        assertThat(fresh(generator).getWorkCenter().getName()).isEqualTo("Building Systems");
    }

    @Test
    void managerCannotMoveAMachineToAWorkCenterOutOfScope() {
        assertThatThrownBy(() -> service.update(manager, compressor.getId(), building.getId(), same(compressor), "ACTIVE"))
                .isInstanceOf(WorkCenterNotAllowedException.class);
        assertThatThrownBy(() -> service.update(manager, compressor.getId(), foreignWc.getId(), same(compressor), "ACTIVE"))
                .isInstanceOf(WorkCenterNotAllowedException.class);
        assertThat(fresh(compressor).getWorkCenter().getName()).isEqualTo("Bay A");
    }

    @Test
    void administratorCannotReachOrMoveIntoAnotherBusiness() {
        assertThatThrownBy(() -> service.update(admin, foreignLathe.getId(), bayA.getId(), same(foreignLathe), "ACTIVE"))
                .isInstanceOf(EquipmentNotFoundException.class);
        assertThatThrownBy(() -> service.update(admin, compressor.getId(), foreignWc.getId(), same(compressor), "ACTIVE"))
                .isInstanceOf(WorkCenterNotAllowedException.class);
        assertThat(fresh(foreignLathe).getWorkCenter().getName()).isEqualTo("Foreign WC");
        assertThat(fresh(compressor).getWorkCenter().getName()).isEqualTo("Bay A");
    }

    @Test
    void unknownIdsAreRefused() {
        assertThatThrownBy(() -> service.update(admin, 999_999_999L, bayA.getId(), same(compressor), "ACTIVE"))
                .isInstanceOf(EquipmentNotFoundException.class);
        assertThatThrownBy(() -> service.update(admin, compressor.getId(), 999_999_999L, same(compressor), "ACTIVE"))
                .isInstanceOf(WorkCenterNotAllowedException.class);
        assertThatThrownBy(() -> service.update(admin, compressor.getId(), null, same(compressor), "ACTIVE"))
                .isInstanceOf(WorkCenterNotAllowedException.class);
    }

    @Test
    void supervisorAndTechnicianAreRefusedEvenForTheirOwnWorkCentersMachine() {
        for (AppUser caller : new AppUser[] {supervisor, tech}) {
            assertThatThrownBy(() -> service.update(caller, compressor.getId(), bayA.getId(),
                    new EquipmentInput("Hacked", "EQ-001", null, null, null), "ACTIVE"))
                    .isInstanceOf(AccessDeniedException.class);
        }
        assertThat(fresh(compressor).getName()).isEqualTo("Shop Air Compressor");
    }

    @Test
    void codeMayStayTheSameButMayNotBecomeAnotherMachinesCode() {
        service.update(admin, compressor.getId(), bayA.getId(), same(compressor), "ACTIVE");          // unchanged
        service.update(admin, compressor.getId(), bayA.getId(),
                new EquipmentInput("Shop Air Compressor", "eq-001", null, null, null), "ACTIVE");       // own code, new case
        assertThat(fresh(compressor).getEquipmentCode()).isEqualTo("eq-001");
        assertThatThrownBy(() -> service.update(admin, compressor.getId(), bayA.getId(),
                new EquipmentInput("Shop Air Compressor", " EQ-004 ", null, null, null), "ACTIVE"))
                .isInstanceOf(DuplicateNameException.class);
        // the name may equal another machine's name
        service.update(admin, compressor.getId(), bayA.getId(),
                new EquipmentInput("Hydraulic Pump", "eq-001", null, null, null), "ACTIVE");
        assertThat(fresh(compressor).getName()).isEqualTo("Hydraulic Pump");
    }

    @Test
    void textRulesApplyToEdits() {
        Long id = compressor.getId();
        Long wc = bayA.getId();
        assertThatThrownBy(() -> service.update(admin, id, wc, new EquipmentInput("  ", "EQ-001", null, null, null), "ACTIVE"))
                .isInstanceOf(InvalidNameException.class).hasMessage("Equipment name is required.");
        assertThatThrownBy(() -> service.update(admin, id, wc, new EquipmentInput("X", " ", null, null, null), "ACTIVE"))
                .hasMessage("Equipment code is required.");
        assertThatThrownBy(() -> service.update(admin, id, wc, new EquipmentInput("x".repeat(101), "EQ-001", null, null, null), "ACTIVE"))
                .isInstanceOf(InvalidNameException.class);
        assertThatThrownBy(() -> service.update(admin, id, wc, new EquipmentInput("X", "EQ-001", "x".repeat(101), null, null), "ACTIVE"))
                .hasMessage("Manufacturer must be 100 characters or fewer.");
        assertThat(fresh(compressor).getName()).isEqualTo("Shop Air Compressor");
    }

    @Test
    void statusMaySwitchBetweenActiveAndOutOfServiceOnly() {
        Long id = compressor.getId();
        service.update(admin, id, bayA.getId(), same(compressor), "OUT_OF_SERVICE");
        assertThat(fresh(compressor).getStatus()).isEqualTo(EquipmentStatus.OUT_OF_SERVICE);
        service.update(admin, id, bayA.getId(), same(compressor), "ACTIVE");
        assertThat(fresh(compressor).getStatus()).isEqualTo(EquipmentStatus.ACTIVE);
        service.update(admin, id, bayA.getId(), same(compressor), "");   // blank keeps the current status
        assertThat(fresh(compressor).getStatus()).isEqualTo(EquipmentStatus.ACTIVE);
        for (String bad : new String[] {"RETIRED", "BROKEN", "active"}) {
            assertThatThrownBy(() -> service.update(admin, id, bayA.getId(), same(compressor), bad))
                    .isInstanceOf(InvalidNameException.class).hasMessage("Choose Active or Out of service.");
        }
        assertThat(fresh(compressor).getStatus()).isEqualTo(EquipmentStatus.ACTIVE);
    }

    @Test
    void retiredEquipmentCannotBeEditedByAnyone() {
        retired(compressor);
        for (AppUser caller : new AppUser[] {admin, manager}) {
            assertThatThrownBy(() -> service.update(caller, compressor.getId(), bayA.getId(),
                    new EquipmentInput("Changed", "EQ-001", null, null, null), "ACTIVE"))
                    .isInstanceOf(EquipmentLockedException.class);
        }
        Equipment e = fresh(compressor);
        assertThat(e.getName()).isEqualTo("Shop Air Compressor");
        assertThat(e.getStatus()).isEqualTo(EquipmentStatus.RETIRED);
    }

    @Test
    void theEntityItselfRefusesToChangeOnceRetired() {
        compressor.retire();
        assertThatThrownBy(() -> compressor.applyEdit(bayA, "X", "Y", null, null, null, EquipmentStatus.ACTIVE))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> pump.applyEdit(bayB, "X", "Y", null, null, null, EquipmentStatus.RETIRED))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ================= the pages =================

    private MockHttpServletRequestBuilder submit(Equipment e, WorkCenter target, String name) {
        return post("/equipment/" + e.getId()).with(csrf())
                .param("workCenterId", target.getId().toString())
                .param("name", name).param("equipmentCode", e.getEquipmentCode())
                .param("manufacturer", "").param("model", "").param("serialNumber", "")
                .param("status", "ACTIVE");
    }

    @Test
    @WithUserDetails("demo.admin")
    void editFormIsPrefilledAndDetailPageLinksToIt() throws Exception {
        mvc.perform(get("/equipment/" + compressor.getId())).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/equipment/" + compressor.getId() + "/edit\"")));
        mvc.perform(get("/equipment/" + compressor.getId() + "/edit")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Edit equipment")))
                .andExpect(content().string(containsString("value=\"Shop Air Compressor\"")))
                .andExpect(content().string(containsString("value=\"EQ-001\"")))
                .andExpect(content().string(containsString("value=\"AC-200\"")))
                .andExpect(content().string(containsString("Out of service")))
                .andExpect(content().string(not(containsString("Foreign"))));
    }

    @Test
    @WithUserDetails("demo.admin")
    void adminSavesAnEditAndReturnsToTheDetailPage() throws Exception {
        mvc.perform(submit(compressor, building, "  Renamed Compressor "))
                .andExpect(redirectedUrl("/equipment/" + compressor.getId()))
                .andExpect(flash().attribute("message", "Changes saved."));
        Equipment e = fresh(compressor);
        assertThat(e.getName()).isEqualTo("Renamed Compressor");
        assertThat(e.getWorkCenter().getName()).isEqualTo("Building Systems");
    }

    @Test
    @WithUserDetails("demo.manager")
    void managerEditsInsideOwnDepartment() throws Exception {
        mvc.perform(get("/equipment/" + pump.getId() + "/edit")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Building Systems"))));
        mvc.perform(submit(pump, bayA, "Pump Moved")).andExpect(redirectedUrl("/equipment/" + pump.getId()));
        assertThat(fresh(pump).getWorkCenter().getName()).isEqualTo("Bay A");
    }

    @Test
    @WithUserDetails("demo.manager")
    void managerGets404ForMachinesOutsideOwnDepartmentOrBusiness() throws Exception {
        mvc.perform(get("/equipment/" + generator.getId() + "/edit")).andExpect(status().isNotFound());
        mvc.perform(get("/equipment/" + foreignLathe.getId() + "/edit")).andExpect(status().isNotFound());
        mvc.perform(submit(generator, bayA, "Stolen")).andExpect(status().isNotFound());
        mvc.perform(submit(foreignLathe, bayA, "Stolen")).andExpect(status().isNotFound());
        assertThat(fresh(generator).getName()).isEqualTo("Backup Generator");
        assertThat(fresh(foreignLathe).getName()).isEqualTo("Foreign Lathe");
    }

    @Test
    @WithUserDetails("demo.manager")
    void managerCannotMoveAMachineOutOfOwnDepartmentThroughTheForm() throws Exception {
        mvc.perform(submit(compressor, building, "Moved Out")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Choose a work center from the list.")));
        mvc.perform(submit(compressor, foreignWc, "Moved Out")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Choose a work center from the list.")));
        Equipment e = fresh(compressor);
        assertThat(e.getWorkCenter().getName()).isEqualTo("Bay A");
        assertThat(e.getName()).isEqualTo("Shop Air Compressor");
    }

    @Test
    @WithUserDetails("demo.admin")
    void adminGets404ForAnotherBusinesssMachineAndBadIds() throws Exception {
        mvc.perform(get("/equipment/" + foreignLathe.getId() + "/edit")).andExpect(status().isNotFound());
        mvc.perform(submit(foreignLathe, bayA, "Stolen")).andExpect(status().isNotFound());
        mvc.perform(get("/equipment/abc/edit")).andExpect(status().isNotFound());
        mvc.perform(get("/equipment/999999999/edit")).andExpect(status().isNotFound());
        mvc.perform(post("/equipment/abc").with(csrf()).param("name", "x")).andExpect(status().isNotFound());
        assertThat(fresh(foreignLathe).getName()).isEqualTo("Foreign Lathe");
    }

    @Test
    @WithUserDetails("demo.admin")
    void validationErrorsShowTheFormAgainWithWhatWasTyped() throws Exception {
        mvc.perform(post("/equipment/" + compressor.getId()).with(csrf())
                        .param("workCenterId", bayA.getId().toString())
                        .param("name", "Typed Name").param("equipmentCode", "  ").param("status", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Equipment code is required.")))
                .andExpect(content().string(containsString("value=\"Typed Name\"")));
        mvc.perform(post("/equipment/" + compressor.getId()).with(csrf())
                        .param("workCenterId", bayA.getId().toString())
                        .param("name", "Typed Name").param("equipmentCode", "eq-004").param("status", "ACTIVE"))
                .andExpect(content().string(containsString("is already in use")));
        mvc.perform(post("/equipment/" + compressor.getId()).with(csrf())
                        .param("workCenterId", bayA.getId().toString())
                        .param("name", "Typed Name").param("equipmentCode", "EQ-001").param("status", "RETIRED"))
                .andExpect(content().string(containsString("Choose Active or Out of service.")));
        Equipment e = fresh(compressor);
        assertThat(e.getName()).isEqualTo("Shop Air Compressor");
        assertThat(e.getStatus()).isEqualTo(EquipmentStatus.ACTIVE);
    }

    @Test
    @WithUserDetails("demo.admin")
    void retiredEquipmentCannotBeEditedThroughThePages() throws Exception {
        retired(compressor);
        mvc.perform(get("/equipment/" + compressor.getId() + "/edit"))
                .andExpect(redirectedUrl("/equipment/" + compressor.getId()))
                .andExpect(flash().attribute("error", "Retired equipment cannot be changed."));
        mvc.perform(submit(compressor, bayA, "Changed"))
                .andExpect(redirectedUrl("/equipment/" + compressor.getId()))
                .andExpect(flash().attribute("error", "Retired equipment cannot be changed."));
        mvc.perform(get("/equipment/" + compressor.getId())).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/edit\""))));
        assertThat(fresh(compressor).getName()).isEqualTo("Shop Air Compressor");
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorIsRefused() throws Exception { refused(); }

    @Test
    @WithUserDetails("demo.tech")
    void technicianIsRefused() throws Exception { refused(); }

    private void refused() throws Exception {
        mvc.perform(get("/equipment/" + compressor.getId() + "/edit")).andExpect(status().isForbidden());
        mvc.perform(submit(compressor, bayA, "Hacked")).andExpect(status().isForbidden());
        assertThat(fresh(compressor).getName()).isEqualTo("Shop Air Compressor");
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorDetailPageHasNoEditLink() throws Exception {
        mvc.perform(get("/equipment/" + compressor.getId())).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/edit\""))));
    }

    @Test
    @WithUserDetails("demo.admin")
    void submitWithoutCsrfTokenIsRefused() throws Exception {
        mvc.perform(post("/equipment/" + compressor.getId()).param("name", "NoToken"))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousIsSentToLogin() throws Exception {
        mvc.perform(get("/equipment/" + compressor.getId() + "/edit")).andExpect(redirectedUrl("/login"));
        mvc.perform(submit(compressor, bayA, "Anon")).andExpect(redirectedUrl("/login"));
    }
}
