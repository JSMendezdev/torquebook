package com.torquebook.org;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Department;
import com.torquebook.domain.Role;
import com.torquebook.equipment.EquipmentTestBase;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;

/**
 * Security review A1: creating departments and work centers is checked INSIDE OrgService,
 * from the caller's stored account, not only by the annotation on the controller.
 */
class OrgCreationAccessTests extends EquipmentTestBase {

    @Autowired UserDetailsService accounts;
    @Autowired EntityManager em;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    private long departmentCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM department", Long.class);
    }

    private long workCenterCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM work_center", Long.class);
    }

    // ================= the service, called directly =================

    @Test
    void onlyAnAdministratorMayCreateADepartment() {
        assertThat(org.createDepartment(admin, "Paint Shop").getBusiness().getId()).isEqualTo(demo.getId());
        for (AppUser u : new AppUser[] {manager, supervisor, tech}) {
            assertThatThrownBy(() -> org.createDepartment(u, "Not Allowed " + u.getUsername()))
                    .as(u.getUsername()).isInstanceOf(AccessDeniedException.class);
        }
    }

    @Test
    void onlyAnAdministratorMayCreateAWorkCenterAndOnlyInOwnBusiness() {
        Long shopFloor = bayA.getDepartment().getId();
        assertThat(org.createWorkCenter(admin, shopFloor, "Bay C").getDepartment().getId()).isEqualTo(shopFloor);
        for (AppUser u : new AppUser[] {manager, supervisor, tech}) {
            assertThatThrownBy(() -> org.createWorkCenter(u, shopFloor, "Bay X " + u.getUsername()))
                    .as(u.getUsername()).isInstanceOf(AccessDeniedException.class);
        }
        Long foreignDept = foreignWc.getDepartment().getId();
        assertThatThrownBy(() -> org.createWorkCenter(admin, foreignDept, "Sneaky"))
                .isInstanceOf(DepartmentNotAllowedException.class);
        assertThatThrownBy(() -> org.createWorkCenter(admin, 999_999_999L, "Nowhere"))
                .isInstanceOf(DepartmentNotAllowedException.class);
        assertThatThrownBy(() -> org.createWorkCenter(admin, null, "Nowhere"))
                .isInstanceOf(DepartmentNotAllowedException.class);
        AppUser foreignAdmin = users.findByUsername("foreign.admin").orElseThrow();
        assertThatThrownBy(() -> org.createWorkCenter(foreignAdmin, shopFloor, "Into Demo"))
                .isInstanceOf(DepartmentNotAllowedException.class);
    }

    @Test
    void nameRulesStillApplyThroughTheCheckedMethods() {
        assertThatThrownBy(() -> org.createDepartment(admin, "   ")).isInstanceOf(InvalidNameException.class);
        assertThatThrownBy(() -> org.createDepartment(admin, "shop floor")).isInstanceOf(DuplicateNameException.class);
        assertThat(org.createDepartment(admin, "  Trimmed Dept  ").getName()).isEqualTo("Trimmed Dept");
    }

    // ================= the attack A1 described =================

    /**
     * The session was created while demo.admin was an Administrator, so it still carries
     * CREATE_DEPARTMENT. The role is then lowered in the database. Since Step 9 the stale
     * session is ended before any controller runs (AccountStateInterceptor), so the request is
     * sent to the login page. The service-level tests above prove the second line of defence:
     * even if a request got through, OrgService reads the stored role and refuses.
     */
    @Test
    void aDemotedAdministratorCannotKeepCreatingWithAnOldSession() throws Exception {
        UserDetails sessionMadeAsAdmin = accounts.loadUserByUsername("demo.admin");
        em.flush();
        em.createNativeQuery("UPDATE app_user SET role = 'TECHNICIAN' WHERE username = 'demo.admin'").executeUpdate();
        em.clear();
        long depts = departmentCount();
        long wcs = workCenterCount();
        mvc.perform(post("/org/departments").with(csrf()).with(user(sessionMadeAsAdmin)).param("name", "Stale Session Dept"))
                .andExpect(redirectedUrl("/login?changed"));
        mvc.perform(post("/org/work-centers").with(csrf()).with(user(sessionMadeAsAdmin))
                        .param("name", "Stale Session WC").param("departmentId", bayA.getDepartment().getId().toString()))
                .andExpect(redirectedUrl("/login?changed"));
        assertThat(departmentCount()).isEqualTo(depts);
        assertThat(workCenterCount()).isEqualTo(wcs);
        // The demoted account itself (a Technician now) is refused by the service.
        AppUser demoted = users.findByUsername("demo.admin").orElseThrow();
        assertThatThrownBy(() -> org.createDepartment(demoted, "Stale Session Dept"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void theWebFormStillWorksForTheAdministratorAndRefusesAForeignDepartment() throws Exception {
        UserDetails adminSession = accounts.loadUserByUsername("demo.admin");
        mvc.perform(post("/org/departments").with(csrf()).with(user(adminSession)).param("name", "Body Shop"))
                .andExpect(flash().attribute("message", "Department \"Body Shop\" created."));
        Department foreign = foreignWc.getDepartment();
        long wcs = workCenterCount();
        mvc.perform(post("/org/work-centers").with(csrf()).with(user(adminSession))
                        .param("name", "Sneaky").param("departmentId", foreign.getId().toString()))
                .andExpect(flash().attribute("error", "Choose a department from your business."));
        assertThat(workCenterCount()).isEqualTo(wcs);
    }

    @Test
    void anotherRoleIsStillStoppedAtTheController() throws Exception {
        for (String who : new String[] {"demo.manager", "demo.supervisor", "demo.tech"}) {
            mvc.perform(post("/org/departments").with(csrf()).with(user(accounts.loadUserByUsername(who)))
                    .param("name", "No")).andExpect(status().isForbidden());
        }
        assertThat(users.findByUsername("demo.admin").orElseThrow().getRole()).isEqualTo(Role.ADMINISTRATOR);
    }
}
