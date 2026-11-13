package com.torquebook.equipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.EquipmentStatus;
import com.torquebook.domain.Role;
import com.torquebook.domain.WorkCenter;
import com.torquebook.org.DuplicateNameException;
import com.torquebook.org.InvalidNameException;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Part C1: registering equipment. The role and scope checks live INSIDE EquipmentService, so
 * the first half of this class calls the service directly, with no controller in the way.
 */
class EquipmentRegisterTests extends EquipmentTestBase {

    private static EquipmentInput input(String name, String code) {
        return new EquipmentInput(name, code, null, null, null);
    }

    // ================= the service itself =================

    @Test
    void administratorMayRegisterInAnyWorkCenterOfOwnBusiness() {
        assertThat(service.register(admin, bayA.getId(), input("Lift", "N-1")).getWorkCenter().getName()).isEqualTo("Bay A");
        assertThat(service.register(admin, building.getId(), input("Boiler", "N-2")).getWorkCenter().getName())
                .isEqualTo("Building Systems");
    }

    @Test
    void departmentManagerMayRegisterInOwnDepartmentsWorkCenters() {
        assertThat(service.register(manager, bayA.getId(), input("Lift", "N-1")).getEquipmentCode()).isEqualTo("N-1");
        assertThat(service.register(manager, bayB.getId(), input("Jack", "N-2")).getEquipmentCode()).isEqualTo("N-2");
    }

    @Test
    void departmentManagerIsRefusedForAnotherDepartmentsWorkCenter() {
        long before = equipment.count();
        assertThatThrownBy(() -> service.register(manager, building.getId(), input("Boiler", "N-1")))
                .isInstanceOf(WorkCenterNotAllowedException.class);
        assertThat(equipment.count()).isEqualTo(before);
    }

    @Test
    void nobodyMayRegisterInAnotherBusinesssWorkCenter() {
        long before = equipment.count();
        for (AppUser caller : new AppUser[] {admin, manager}) {
            assertThatThrownBy(() -> service.register(caller, foreignWc.getId(), input("Spy", "N-1")))
                    .isInstanceOf(WorkCenterNotAllowedException.class);
        }
        assertThat(equipment.count()).isEqualTo(before);
    }

    @Test
    void unknownOrMissingWorkCenterIdIsRefused() {
        assertThatThrownBy(() -> service.register(admin, 999_999_999L, input("Lift", "N-1")))
                .isInstanceOf(WorkCenterNotAllowedException.class);
        assertThatThrownBy(() -> service.register(admin, null, input("Lift", "N-1")))
                .isInstanceOf(WorkCenterNotAllowedException.class);
    }

    @Test
    void supervisorAndTechnicianAreRefusedEvenForTheirOwnWorkCenter() {
        long before = equipment.count();
        for (AppUser caller : new AppUser[] {supervisor, tech}) {
            assertThatThrownBy(() -> service.register(caller, bayA.getId(), input("Lift", "N-1")))
                    .isInstanceOf(AccessDeniedException.class);
        }
        assertThat(equipment.count()).isEqualTo(before);
    }

    @Test
    void departmentManagerWithNoDepartmentCannotRegisterAnywhere() {
        AppUser loose = new AppUser(demo, "m2", "h", "M2", Role.DEPARTMENT_MANAGER);
        assertThatThrownBy(() -> service.register(loose, bayA.getId(), input("Lift", "N-1")))
                .isInstanceOf(WorkCenterNotAllowedException.class);
    }

    @Test
    void theTextRulesStillApplyOnThisPath() {
        assertThatThrownBy(() -> service.register(manager, bayA.getId(), input("Lift", "  ")))
                .isInstanceOf(InvalidNameException.class).hasMessage("Equipment code is required.");
        assertThatThrownBy(() -> service.register(manager, bayA.getId(), input("Lift", "eq-001")))
                .isInstanceOf(DuplicateNameException.class);
        // names may repeat; the role check comes before the text rules
        assertThat(service.register(manager, bayB.getId(), input("Shop Air Compressor", "N-9")).getName())
                .isEqualTo("Shop Air Compressor");
        assertThatThrownBy(() -> service.register(tech, bayA.getId(), input("", "")))
                .isInstanceOf(AccessDeniedException.class);
    }

    // ================= the pages =================

    private MockHttpServletRequestBuilder submit(WorkCenter wc, String name, String code) {
        return post("/equipment").with(csrf())
                .param("workCenterId", wc.getId().toString())
                .param("name", name).param("equipmentCode", code)
                .param("manufacturer", "").param("model", "").param("serialNumber", "");
    }

    @Test
    @WithUserDetails("demo.admin")
    void adminFormOffersEveryWorkCenterOfOwnBusinessOnly() throws Exception {
        mvc.perform(get("/equipment/new")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Bay A (Shop Floor)")))
                .andExpect(content().string(containsString("Bay B (Shop Floor)")))
                .andExpect(content().string(containsString("Building Systems (Facilities)")))
                .andExpect(content().string(not(containsString("Foreign"))));
    }

    @Test
    @WithUserDetails("demo.manager")
    void managerFormOffersOnlyOwnDepartmentsWorkCenters() throws Exception {
        mvc.perform(get("/equipment/new")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Bay A (Shop Floor)")))
                .andExpect(content().string(containsString("Bay B (Shop Floor)")))
                .andExpect(content().string(not(containsString("Building Systems"))))
                .andExpect(content().string(not(containsString("Foreign"))));
    }

    @Test
    @WithUserDetails("demo.admin")
    void adminRegistersAndLandsOnTheNewDetailPage() throws Exception {
        mvc.perform(post("/equipment").with(csrf())
                        .param("workCenterId", building.getId().toString())
                        .param("name", "  Roof Chiller ").param("equipmentCode", " N-100 ")
                        .param("manufacturer", " Fictional Cooling ").param("model", "RC-9").param("serialNumber", "   "))
                .andExpect(status().is3xxRedirection());
        Equipment created = byCode("n-100");
        assertThat(created.getName()).isEqualTo("Roof Chiller");
        assertThat(created.getEquipmentCode()).isEqualTo("N-100");
        assertThat(created.getManufacturer()).isEqualTo("Fictional Cooling");
        assertThat(created.getSerialNumber()).isNull();
        assertThat(created.getStatus()).isEqualTo(EquipmentStatus.ACTIVE);
        assertThat(created.getWorkCenter().getName()).isEqualTo("Building Systems");
        mvc.perform(get("/equipment/" + created.getId())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Roof Chiller")));
    }

    @Test
    @WithUserDetails("demo.admin")
    void redirectGoesToTheNewMachinesDetailUrl() throws Exception {
        String location = mvc.perform(submit(bayA, "Lift", "N-1")).andReturn().getResponse().getRedirectedUrl();
        assertThat(location).isEqualTo("/equipment/" + byCode("n-1").getId());
    }

    @Test
    @WithUserDetails("demo.manager")
    void managerRegistersInOwnDepartment() throws Exception {
        mvc.perform(submit(bayB, "Tire Changer", "N-200")).andExpect(status().is3xxRedirection());
        assertThat(byCode("n-200").getWorkCenter().getName()).isEqualTo("Bay B");
    }

    @Test
    @WithUserDetails("demo.manager")
    void managerSubmittingAnotherDepartmentsWorkCenterIdIsRefused() throws Exception {
        long before = equipment.count();
        mvc.perform(submit(building, "Sneaky", "N-300")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Choose a work center from the list.")));
        assertThat(equipment.count()).isEqualTo(before);
    }

    @Test
    @WithUserDetails("demo.manager")
    void managerSubmittingAnotherBusinesssWorkCenterIdIsRefused() throws Exception {
        long before = equipment.count();
        mvc.perform(submit(foreignWc, "Sneaky", "N-300")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Choose a work center from the list.")))
                .andExpect(content().string(not(containsString("Foreign"))));
        assertThat(equipment.count()).isEqualTo(before);
    }

    @Test
    @WithUserDetails("demo.admin")
    void adminSubmittingAnotherBusinesssOrUnknownWorkCenterIdIsRefused() throws Exception {
        long before = equipment.count();
        mvc.perform(submit(foreignWc, "Sneaky", "N-300"))
                .andExpect(content().string(containsString("Choose a work center from the list.")));
        mvc.perform(post("/equipment").with(csrf()).param("workCenterId", "999999999")
                        .param("name", "Ghost").param("equipmentCode", "N-301"))
                .andExpect(content().string(containsString("Choose a work center from the list.")));
        mvc.perform(post("/equipment").with(csrf()).param("name", "Ghost").param("equipmentCode", "N-302"))
                .andExpect(content().string(containsString("Choose a work center from the list.")));
        assertThat(equipment.count()).isEqualTo(before);
    }

    @Test
    @WithUserDetails("demo.admin")
    void nonNumericWorkCenterIdIsAClientErrorNotAServerError() throws Exception {
        mvc.perform(post("/equipment").with(csrf()).param("workCenterId", "abc")
                        .param("name", "Ghost").param("equipmentCode", "N-303"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @WithUserDetails("demo.admin")
    void validationErrorsShowTheFormAgainWithWhatWasTyped() throws Exception {
        long before = equipment.count();
        mvc.perform(submit(bayA, "Half Typed Machine", "   ")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Equipment code is required.")))
                .andExpect(content().string(containsString("value=\"Half Typed Machine\"")));
        mvc.perform(submit(bayA, "", "N-400"))
                .andExpect(content().string(containsString("Equipment name is required.")));
        mvc.perform(submit(bayA, "x".repeat(101), "N-400"))
                .andExpect(content().string(containsString("Equipment name must be 100 characters or fewer.")));
        mvc.perform(submit(bayA, "Lift", "x".repeat(101)))
                .andExpect(content().string(containsString("Equipment code must be 100 characters or fewer.")));
        assertThat(equipment.count()).isEqualTo(before);
    }

    @Test
    @WithUserDetails("demo.admin")
    void duplicateCodeIsRefusedButDuplicateNameIsAllowed() throws Exception {
        long before = equipment.count();
        mvc.perform(submit(bayB, "Another", " eq-001 ")).andExpect(status().isOk())
                .andExpect(content().string(containsString("is already in use")));
        assertThat(equipment.count()).isEqualTo(before);
        mvc.perform(submit(bayB, "Shop Air Compressor", "N-500")).andExpect(status().is3xxRedirection());
        assertThat(equipment.count()).isEqualTo(before + 1);
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorIsRefusedOnFormAndSubmit() throws Exception { refused(); }

    @Test
    @WithUserDetails("demo.tech")
    void technicianIsRefusedOnFormAndSubmit() throws Exception { refused(); }

    private void refused() throws Exception {
        long before = equipment.count();
        mvc.perform(get("/equipment/new")).andExpect(status().isForbidden());
        mvc.perform(submit(bayA, "Nope", "N-600")).andExpect(status().isForbidden());
        assertThat(equipment.count()).isEqualTo(before);
        mvc.perform(get("/equipment")).andExpect(content().string(not(containsString("Register equipment"))));
    }

    @Test
    @WithUserDetails("demo.manager")
    void listPageOffersRegisterToRolesThatMay() throws Exception {
        mvc.perform(get("/equipment")).andExpect(content().string(containsString("href=\"/equipment/new\"")));
    }

    @Test
    @WithUserDetails("demo.admin")
    void submitWithoutCsrfTokenIsRefused() throws Exception {
        mvc.perform(post("/equipment").param("workCenterId", bayA.getId().toString())
                        .param("name", "NoToken").param("equipmentCode", "N-700"))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousIsSentToLogin() throws Exception {
        mvc.perform(get("/equipment/new")).andExpect(redirectedUrl("/login"));
        mvc.perform(submit(bayA, "Anon", "N-800")).andExpect(redirectedUrl("/login"));
    }
}
