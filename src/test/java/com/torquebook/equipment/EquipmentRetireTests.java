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
import jakarta.persistence.EntityManager;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.transaction.annotation.Transactional;

/** Part C3: retiring equipment. Administrator only; retired is final and locked. */
class EquipmentRetireTests extends EquipmentTestBase {

    @Autowired EntityManager em;

    private Equipment fresh(Equipment e) {
        em.flush();
        em.clear();
        return equipment.findById(e.getId()).orElseThrow();
    }

    private List<String> codes(AppUser user, StatusFilter filter) {
        return service.listVisibleTo(user, "", filter, 0).getContent().stream()
                .map(Equipment::getEquipmentCode).toList();
    }

    // ================= the service itself =================

    @Test
    void administratorRetiresAMachine() {
        service.retire(admin, compressor.getId());
        assertThat(fresh(compressor).getStatus()).isEqualTo(EquipmentStatus.RETIRED);
        assertThat(equipment.existsById(compressor.getId())).isTrue(); // retired, not deleted
    }

    @Test
    void onlyTheAdministratorMayRetire() {
        for (AppUser caller : new AppUser[] {manager, supervisor, tech}) {
            assertThatThrownBy(() -> service.retire(caller, compressor.getId()))
                    .as("role %s", caller.getRole()).isInstanceOf(AccessDeniedException.class);
        }
        assertThat(fresh(compressor).getStatus()).isEqualTo(EquipmentStatus.ACTIVE);
    }

    @Test
    void administratorCannotRetireAnotherBusinesssMachineOrAnUnknownOne() {
        assertThatThrownBy(() -> service.retire(admin, foreignLathe.getId()))
                .isInstanceOf(EquipmentNotFoundException.class);
        assertThatThrownBy(() -> service.retire(admin, 999_999_999L))
                .isInstanceOf(EquipmentNotFoundException.class);
        assertThatThrownBy(() -> service.retire(admin, null))
                .isInstanceOf(EquipmentNotFoundException.class);
        assertThat(fresh(foreignLathe).getStatus()).isEqualTo(EquipmentStatus.ACTIVE);
    }

    @Test
    void retiredIsFinal() {
        service.retire(admin, compressor.getId());
        Long id = compressor.getId();
        // cannot be retired again, edited, or set back to Active or Out of service
        assertThatThrownBy(() -> service.retire(admin, id)).isInstanceOf(EquipmentLockedException.class);
        for (String status : new String[] {"ACTIVE", "OUT_OF_SERVICE", ""}) {
            assertThatThrownBy(() -> service.update(admin, id, bayA.getId(),
                    new EquipmentInput("Shop Air Compressor", "EQ-001", null, null, null), status))
                    .isInstanceOf(EquipmentLockedException.class);
        }
        assertThat(fresh(compressor).getStatus()).isEqualTo(EquipmentStatus.RETIRED);
    }

    @Test
    void retiredMachinesStayReadableAndTheirCodeStaysTaken() {
        service.retire(admin, compressor.getId());
        assertThat(service.requireVisibleTo(admin, compressor.getId()).getName()).isEqualTo("Shop Air Compressor");
        assertThat(service.requireVisibleTo(supervisor, compressor.getId()).isRetired()).isTrue();
        assertThatThrownBy(() -> service.register(admin, bayA.getId(), new EquipmentInput("New", "eq-001", null, null, null)))
                .isInstanceOf(com.torquebook.org.DuplicateNameException.class);
    }

    @Test
    void retiredMachinesAreHiddenFromTheDefaultListAndShownWhenAskedFor() {
        service.retire(admin, compressor.getId());
        assertThat(codes(admin, StatusFilter.CURRENT)).containsExactly("EQ-002", "EQ-004", "EQ-003");
        assertThat(codes(admin, StatusFilter.RETIRED)).containsExactly("EQ-001");
        assertThat(codes(admin, StatusFilter.ALL)).containsExactly("EQ-002", "EQ-004", "EQ-001", "EQ-003");
    }

    @Test
    void theStatusFilterNeverWidensScope() {
        service.retire(admin, generator.getId());   // Facilities
        service.retire(admin, pump.getId());        // Shop Floor, Bay B
        assertThat(codes(manager, StatusFilter.RETIRED)).containsExactly("EQ-004");
        assertThat(codes(manager, StatusFilter.ALL)).containsExactly("EQ-004", "EQ-001");
        assertThat(codes(supervisor, StatusFilter.RETIRED)).isEmpty();
        assertThat(codes(supervisor, StatusFilter.ALL)).containsExactly("EQ-001");
        assertThat(codes(tech, StatusFilter.ALL)).isEmpty();
        assertThat(codes(admin, StatusFilter.ALL)).doesNotContain("FX-001");
    }

    @Test
    void unknownFilterValuesMeanCurrent() {
        assertThat(StatusFilter.from("retired")).isEqualTo(StatusFilter.RETIRED);
        assertThat(StatusFilter.from("ALL")).isEqualTo(StatusFilter.ALL);
        assertThat(StatusFilter.from("garbage")).isEqualTo(StatusFilter.CURRENT);
        assertThat(StatusFilter.from(null)).isEqualTo(StatusFilter.CURRENT);
    }

    @Test
    void retireRunsInsideOneTransaction() throws Exception {
        // The atomic boundary that Step 5D will also use to cancel open tasks. With only one
        // change today there is nothing to half-save; this guards that the boundary exists.
        assertThat(EquipmentService.class.getMethod("retire", AppUser.class, Long.class)
                .isAnnotationPresent(Transactional.class)).isTrue();
    }

    // ================= the pages =================

    @Test
    @WithUserDetails("demo.admin")
    void adminRetiresFromTheDetailPage() throws Exception {
        String url = "/equipment/" + compressor.getId();
        mvc.perform(get(url)).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"retire-form\"")));
        mvc.perform(post(url + "/retire").with(csrf()))
                .andExpect(redirectedUrl(url))
                .andExpect(flash().attribute("message", "Equipment \"EQ-001\" retired."));
        assertThat(fresh(compressor).getStatus()).isEqualTo(EquipmentStatus.RETIRED);
        mvc.perform(get(url)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Retired")))
                .andExpect(content().string(containsString("cannot be reactivated")))
                .andExpect(content().string(not(containsString("id=\"retire-form\""))))
                .andExpect(content().string(not(containsString("/edit\""))));
        mvc.perform(post(url + "/retire").with(csrf()))
                .andExpect(flash().attribute("error", "This equipment is already retired."));
    }

    @Test
    @WithUserDetails("demo.admin")
    void listHidesRetiredByDefaultAndShowsThemMarkedRetiredWhenAsked() throws Exception {
        service.retire(admin, compressor.getId());
        mvc.perform(get("/equipment")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("EQ-001"))))
                .andExpect(content().string(containsString("EQ-004")));
        mvc.perform(get("/equipment").param("show", "retired")).andExpect(status().isOk())
                .andExpect(content().string(containsString("EQ-001")))
                .andExpect(content().string(containsString(">Retired</span></td>")))
                .andExpect(content().string(not(containsString("EQ-004"))));
        mvc.perform(get("/equipment").param("show", "all")).andExpect(status().isOk())
                .andExpect(content().string(containsString("EQ-001")))
                .andExpect(content().string(containsString("EQ-004")));
        mvc.perform(get("/equipment").param("show", "garbage")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("EQ-001"))));
    }

    @Test
    @WithUserDetails("demo.manager")
    void managerIsRefusedAndHasNoRetireButton() throws Exception { refused(true); }

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorIsRefusedAndHasNoRetireButton() throws Exception { refused(true); }

    @Test
    @WithUserDetails("demo.tech")
    void technicianIsRefused() throws Exception { refused(false); }

    private void refused(boolean canSeeDetail) throws Exception {
        String url = "/equipment/" + compressor.getId();
        mvc.perform(post(url + "/retire").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/equipment/" + foreignLathe.getId() + "/retire").with(csrf())).andExpect(status().isForbidden());
        assertThat(fresh(compressor).getStatus()).isEqualTo(EquipmentStatus.ACTIVE);
        if (canSeeDetail) {
            mvc.perform(get(url)).andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("id=\"retire-form\""))));
        }
    }

    @Test
    @WithUserDetails("demo.admin")
    void outOfScopeAndBadIdsReturn404() throws Exception {
        mvc.perform(post("/equipment/" + foreignLathe.getId() + "/retire").with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/equipment/999999999/retire").with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/equipment/abc/retire").with(csrf())).andExpect(status().isNotFound());
        assertThat(fresh(foreignLathe).getStatus()).isEqualTo(EquipmentStatus.ACTIVE);
    }

    @Test
    @WithUserDetails("demo.admin")
    void retiringNeedsAPostWithACsrfToken() throws Exception {
        String url = "/equipment/" + compressor.getId() + "/retire";
        mvc.perform(post(url)).andExpect(status().isForbidden());        // no token
        mvc.perform(get(url)).andExpect(status().is4xxClientError());    // a link cannot retire
        assertThat(fresh(compressor).getStatus()).isEqualTo(EquipmentStatus.ACTIVE);
    }

    @Test
    void anonymousIsSentToLogin() throws Exception {
        mvc.perform(post("/equipment/" + compressor.getId() + "/retire").with(csrf()))
                .andExpect(redirectedUrl("/login"));
    }
}
