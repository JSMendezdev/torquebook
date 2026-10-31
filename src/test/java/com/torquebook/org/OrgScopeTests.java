package com.torquebook.org;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Department;
import com.torquebook.domain.Role;
import com.torquebook.domain.WorkCenter;
import java.util.List;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeded org: Shop Floor (Bay A, Bay B) and Facilities (Building Systems). Admin: none;
 * manager: Shop Floor; supervisor and technician: Shop Floor / Bay A. Each test also adds a
 * second business with its own data, which nobody here may ever see.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OrgScopeTests {

    @Autowired OrgScope scope;
    @Autowired OrgService org;
    @Autowired AppUserRepository users;
    @Autowired BusinessRepository businesses;
    @Autowired MockMvc mvc;

    AppUser admin, manager, supervisor, tech;
    Business other;
    Department foreignDept;
    WorkCenter foreignWc;

    @BeforeEach
    void setUp() {
        admin = users.findByUsername("demo.admin").orElseThrow();
        manager = users.findByUsername("demo.manager").orElseThrow();
        supervisor = users.findByUsername("demo.supervisor").orElseThrow();
        tech = users.findByUsername("demo.tech").orElseThrow();
        other = businesses.save(new Business("Other Co"));
        foreignDept = org.createDepartment(other, "Foreign Dept");
        foreignWc = org.createWorkCenter(other, foreignDept, "Foreign WC");
        users.save(new AppUser(other, "foreign.user", "h", "Foreign Person",
                Role.TECHNICIAN, foreignDept, foreignWc));
    }

    private static List<String> deptNames(List<Department> l) { return l.stream().map(Department::getName).toList(); }
    private static List<String> wcNames(List<WorkCenter> l) { return l.stream().map(WorkCenter::getName).toList(); }
    private static List<String> userNames(List<AppUser> l) { return l.stream().map(AppUser::getUsername).toList(); }

    // ---- Administrator: whole business, nothing from another business ----
    @Test
    void administratorSeesWholeOwnBusinessOnly() {
        assertThat(deptNames(scope.departmentsVisibleTo(admin))).containsExactlyInAnyOrder("Shop Floor", "Facilities");
        assertThat(wcNames(scope.workCentersVisibleTo(admin))).containsExactlyInAnyOrder("Bay A", "Bay B", "Building Systems");
        assertThat(userNames(scope.usersVisibleTo(admin)))
                .containsExactlyInAnyOrder("demo.admin", "demo.manager", "demo.supervisor", "demo.tech");
        assertThat(scope.canAccessDepartment(admin, foreignDept)).isFalse();
        assertThat(scope.canAccessWorkCenter(admin, foreignWc)).isFalse();
    }

    // ---- Department Manager: own department only ----
    @Test
    void managerSeesOnlyOwnDepartment() {
        assertThat(deptNames(scope.departmentsVisibleTo(manager))).containsExactly("Shop Floor");
        assertThat(wcNames(scope.workCentersVisibleTo(manager))).containsExactlyInAnyOrder("Bay A", "Bay B");
        assertThat(userNames(scope.usersVisibleTo(manager)))
                .containsExactlyInAnyOrder("demo.manager", "demo.supervisor", "demo.tech");
    }

    @Test
    void managerCannotAccessOtherDepartmentOrItsWorkCenters() {
        Department facilities = scope.departmentsVisibleTo(admin).stream()
                .filter(d -> d.getName().equals("Facilities")).findFirst().orElseThrow();
        WorkCenter building = scope.workCentersVisibleTo(admin).stream()
                .filter(w -> w.getName().equals("Building Systems")).findFirst().orElseThrow();
        assertThat(scope.canAccessDepartment(manager, facilities)).isFalse();
        assertThat(scope.canAccessWorkCenter(manager, building)).isFalse();
        assertThat(scope.canAccessDepartment(manager, foreignDept)).isFalse();
    }

    @Test
    void managerWithNoDepartmentSeesNothing() {
        Business biz = manager.getBusiness();
        AppUser unassigned = new AppUser(biz, "u", "h", "U", Role.DEPARTMENT_MANAGER);
        assertThat(scope.departmentsVisibleTo(unassigned)).isEmpty();
        assertThat(scope.workCentersVisibleTo(unassigned)).isEmpty();
        assertThat(scope.usersVisibleTo(unassigned)).isEmpty();
    }

    // ---- Supervisor: own work center only ----
    @Test
    void supervisorSeesOnlyOwnWorkCenter() {
        assertThat(deptNames(scope.departmentsVisibleTo(supervisor))).isEmpty();
        assertThat(wcNames(scope.workCentersVisibleTo(supervisor))).containsExactly("Bay A");
        assertThat(userNames(scope.usersVisibleTo(supervisor)))
                .containsExactlyInAnyOrder("demo.supervisor", "demo.tech");
    }

    @Test
    void supervisorCannotAccessSiblingWorkCenterInSameDepartment() {
        WorkCenter bayB = scope.workCentersVisibleTo(admin).stream()
                .filter(w -> w.getName().equals("Bay B")).findFirst().orElseThrow();
        assertThat(scope.canAccessWorkCenter(supervisor, bayB)).isFalse();
        assertThat(scope.canAccessWorkCenter(supervisor, foreignWc)).isFalse();
    }

    @Test
    void supervisorWithNoWorkCenterSeesNothing() {
        AppUser unassigned = new AppUser(supervisor.getBusiness(), "u2", "h", "U2", Role.WORK_CENTER_SUPERVISOR);
        assertThat(scope.workCentersVisibleTo(unassigned)).isEmpty();
        assertThat(scope.usersVisibleTo(unassigned)).isEmpty();
    }

    // ---- Technician: no org visibility ----
    @Test
    void technicianSeesNoOrgStructure() {
        assertThat(scope.departmentsVisibleTo(tech)).isEmpty();
        assertThat(scope.workCentersVisibleTo(tech)).isEmpty();
        assertThat(scope.usersVisibleTo(tech)).isEmpty();
    }

    // ---- the web page applies the same scope ----
    @Test
    @WithUserDetails("demo.manager")
    void managerPageShowsOwnDepartmentOnly() throws Exception {
        mvc.perform(get("/org")).andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("Bay B")))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Facilities"))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Building Systems"))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Foreign"))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Create department"))));
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorPageShowsOwnWorkCenterOnly() throws Exception {
        mvc.perform(get("/org")).andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("Bay A")))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Bay B"))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Facilities"))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Create department"))));
    }

    @Test
    @WithUserDetails("demo.admin")
    void adminPageNeverShowsAnotherBusiness() throws Exception {
        mvc.perform(get("/org")).andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("Facilities")))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Foreign"))));
    }

    @Test
    @WithUserDetails("demo.tech")
    void technicianPageIsForbidden() throws Exception {
        mvc.perform(get("/org")).andExpect(status().isForbidden());
    }
}
