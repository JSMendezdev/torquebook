package com.torquebook.org;

import static org.assertj.core.api.Assertions.assertThat;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Department;
import com.torquebook.domain.DepartmentRepository;
import com.torquebook.domain.Option;
import com.torquebook.domain.Role;
import com.torquebook.domain.WorkCenter;
import com.torquebook.domain.WorkCenterRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeded org: Shop Floor (Bay A, Bay B) and Facilities (Building Systems). Admin: none;
 * manager: Shop Floor; supervisor and technician: Shop Floor / Bay A. Each test also adds a
 * second business with its own data, which nobody here may ever see.
 */
@SpringBootTest
@Transactional
class OrgScopeTests {

    @Autowired OrgScope scope;
    @Autowired OrgService org;
    @Autowired AppUserRepository users;
    @Autowired BusinessRepository businesses;
    @Autowired DepartmentRepository departments;
    @Autowired WorkCenterRepository workCenters;

    AppUser admin, manager, supervisor, tech;
    Business demo, other;
    Department foreignDept;
    WorkCenter foreignWc;

    @BeforeEach
    void setUp() {
        admin = users.findByUsername("demo.admin").orElseThrow();
        manager = users.findByUsername("demo.manager").orElseThrow();
        supervisor = users.findByUsername("demo.supervisor").orElseThrow();
        tech = users.findByUsername("demo.tech").orElseThrow();
        demo = admin.getBusiness();
        other = businesses.save(new Business("Other Co"));
        foreignDept = org.createDepartment(other, "Foreign Dept");
        foreignWc = org.createWorkCenter(other, foreignDept, "Foreign WC");
        users.save(new AppUser(other, "foreign.user", "h", "Foreign Person",
                Role.TECHNICIAN, foreignDept, foreignWc));
    }

    private List<String> depts(AppUser u, String q) {
        return scope.departmentsVisibleTo(u, q, 0).getContent().stream().map(Department::getName).toList();
    }
    private List<String> wcs(AppUser u, String q) {
        return scope.workCentersVisibleTo(u, q, 0).getContent().stream().map(WorkCenter::getName).toList();
    }
    private List<String> people(AppUser u, String q) {
        return scope.usersVisibleTo(u, q, 0).getContent().stream().map(AppUser::getUsername).toList();
    }
    private Department dept(String name) {
        return departments.findByBusinessAndNameKey(demo, NameRules.key(name)).orElseThrow();
    }
    private WorkCenter wc(String name) {
        return workCenters.findByBusinessAndNameKey(demo, NameRules.key(name)).orElseThrow();
    }

    // ---- Administrator: whole business, nothing from another business ----
    @Test
    void administratorSeesWholeOwnBusinessOnly() {
        assertThat(depts(admin, "")).containsExactly("Facilities", "Shop Floor");
        assertThat(wcs(admin, "")).containsExactly("Bay A", "Bay B", "Building Systems");
        assertThat(people(admin, "")).containsExactly("demo.admin", "demo.manager", "demo.supervisor", "demo.tech",
                "demo.tech.bayb", "demo.tech.facilities");
        assertThat(scope.canAccessDepartment(admin, foreignDept)).isFalse();
        assertThat(scope.canAccessWorkCenter(admin, foreignWc)).isFalse();
    }

    @Test
    void searchNeverReachesAnotherBusiness() {
        assertThat(depts(admin, "Foreign")).isEmpty();
        assertThat(wcs(admin, "Foreign")).isEmpty();
        assertThat(people(admin, "foreign")).isEmpty();
    }

    // ---- Department Manager: own department only ----
    @Test
    void managerSeesOnlyOwnDepartment() {
        assertThat(depts(manager, "")).containsExactly("Shop Floor");
        assertThat(wcs(manager, "")).containsExactly("Bay A", "Bay B");
        assertThat(people(manager, "")).containsExactly("demo.manager", "demo.supervisor", "demo.tech", "demo.tech.bayb");
    }

    @Test
    void managerCannotAccessOtherDepartmentOrItsWorkCenters() {
        assertThat(scope.canAccessDepartment(manager, dept("Shop Floor"))).isTrue();
        assertThat(scope.canAccessDepartment(manager, dept("Facilities"))).isFalse();
        assertThat(scope.canAccessWorkCenter(manager, wc("Building Systems"))).isFalse();
        assertThat(scope.canAccessDepartment(manager, foreignDept)).isFalse();
        assertThat(scope.canAccessWorkCenter(manager, foreignWc)).isFalse();
    }

    @Test
    void managerSearchCannotWidenScope() {
        assertThat(depts(manager, "Facilities")).isEmpty();
        assertThat(wcs(manager, "Building")).isEmpty();
        assertThat(people(manager, "admin")).isEmpty();
        assertThat(wcs(manager, "bay")).containsExactly("Bay A", "Bay B");
    }

    @Test
    void managerWithNoDepartmentSeesNothing() {
        AppUser unassigned = new AppUser(demo, "u", "h", "U", Role.DEPARTMENT_MANAGER);
        assertThat(depts(unassigned, "")).isEmpty();
        assertThat(wcs(unassigned, "")).isEmpty();
        assertThat(people(unassigned, "")).isEmpty();
    }

    // ---- Supervisor: own work center only ----
    @Test
    void supervisorSeesOnlyOwnWorkCenter() {
        assertThat(depts(supervisor, "")).isEmpty();
        assertThat(wcs(supervisor, "")).containsExactly("Bay A");
        assertThat(people(supervisor, "")).containsExactly("demo.supervisor", "demo.tech");
    }

    @Test
    void supervisorCannotAccessSiblingWorkCenterInSameDepartment() {
        assertThat(scope.canAccessWorkCenter(supervisor, wc("Bay A"))).isTrue();
        assertThat(scope.canAccessWorkCenter(supervisor, wc("Bay B"))).isFalse();
        assertThat(scope.canAccessWorkCenter(supervisor, foreignWc)).isFalse();
        assertThat(scope.canAccessDepartment(supervisor, dept("Shop Floor"))).isFalse();
    }

    @Test
    void supervisorSearchCannotWidenScope() {
        assertThat(wcs(supervisor, "Bay B")).isEmpty();
        assertThat(people(supervisor, "morgan")).isEmpty();
    }

    @Test
    void supervisorWithNoWorkCenterSeesNothing() {
        AppUser unassigned = new AppUser(demo, "u2", "h", "U2", Role.WORK_CENTER_SUPERVISOR);
        assertThat(wcs(unassigned, "")).isEmpty();
        assertThat(people(unassigned, "")).isEmpty();
    }

    // ---- Technician: no org visibility ----
    @Test
    void technicianSeesNoOrgStructure() {
        assertThat(depts(tech, "")).isEmpty();
        assertThat(wcs(tech, "")).isEmpty();
        assertThat(people(tech, "")).isEmpty();
        assertThat(scope.canAccessWorkCenter(tech, wc("Bay A"))).isFalse();
    }

    // ---- search ----
    @Test
    void searchIsCaseInsensitiveAndMatchesAnywhereInTheName() {
        assertThat(wcs(admin, "BAY")).containsExactly("Bay A", "Bay B");
        assertThat(wcs(admin, "systems")).containsExactly("Building Systems");
        assertThat(depts(admin, "  floor ")).containsExactly("Shop Floor");
    }

    @Test
    void peopleAreSearchedByDisplayNameOrUsername() {
        assertThat(people(admin, "TAYLOR")).containsExactly("demo.tech");
        assertThat(people(admin, "demo.sup")).containsExactly("demo.supervisor");
    }

    @Test
    void percentUnderscoreAndBangAreMatchedAsOrdinaryText() {
        org.createDepartment(demo, "100% Synthetic");
        org.createDepartment(demo, "A_B Shop");
        org.createDepartment(demo, "Wow! Dept");
        assertThat(depts(admin, "%")).containsExactly("100% Synthetic");
        assertThat(depts(admin, "_")).containsExactly("A_B Shop");
        assertThat(depts(admin, "!")).containsExactly("Wow! Dept");
        assertThat(depts(admin, "")).hasSize(5);
    }

    @Test
    void veryLongSearchIsCappedNotAnError() {
        assertThat(depts(admin, "x".repeat(5000))).isEmpty();
    }

    // ---- paging ----
    private Department thirtyWorkCentersAndPeople() {
        Department d = org.createDepartment(demo, "Paging Dept");
        for (int i = 1; i <= 30; i++) {
            String n = String.format("%02d", i);
            WorkCenter w = org.createWorkCenter(demo, d, "PG WC " + n);
            users.save(new AppUser(demo, "pg.user" + n, "h", "Paging Person " + n, Role.TECHNICIAN, d, w));
        }
        return d;
    }

    @Test
    void listsComeBackOnePageAtATime() {
        thirtyWorkCentersAndPeople();
        Page<WorkCenter> first = scope.workCentersVisibleTo(admin, "", 0);
        Page<WorkCenter> second = scope.workCentersVisibleTo(admin, "", 1);
        assertThat(first.getTotalElements()).isEqualTo(33);
        assertThat(first.getTotalPages()).isEqualTo(2);
        assertThat(first.getContent()).hasSize(Paging.PAGE_SIZE);
        assertThat(second.getContent()).hasSize(8);
        assertThat(first.getContent()).doesNotContainAnyElementsOf(second.getContent());
        assertThat(first.getContent().get(0).getName()).isEqualTo("Bay A");
        assertThat(second.getContent().get(7).getName()).isEqualTo("PG WC 30");
    }

    @Test
    void peopleListIsPagedAndOrderedByUsername() {
        thirtyWorkCentersAndPeople();
        Page<AppUser> first = scope.usersVisibleTo(admin, "", 0);
        assertThat(first.getTotalElements()).isEqualTo(36);   // 6 seeded demo users + 30 added here
        assertThat(first.getContent()).hasSize(25);
        assertThat(first.getContent().get(0).getUsername()).isEqualTo("demo.admin");
        assertThat(scope.usersVisibleTo(admin, "", 1).getContent()).hasSize(11);
    }

    @Test
    void pagingAppliesInsideAScopeToo() {
        Department d = thirtyWorkCentersAndPeople();
        AppUser pagingManager = new AppUser(demo, "pg.mgr", "h", "PG Manager", Role.DEPARTMENT_MANAGER, d, null);
        Page<WorkCenter> first = scope.workCentersVisibleTo(pagingManager, "", 0);
        assertThat(first.getTotalElements()).isEqualTo(30);
        assertThat(first.getContent()).hasSize(25).allMatch(w -> w.getName().startsWith("PG WC"));
        assertThat(scope.usersVisibleTo(pagingManager, "", 1).getContent()).hasSize(5);
    }

    @Test
    void searchAndPagingCombine() {
        thirtyWorkCentersAndPeople();
        Page<WorkCenter> hits = scope.workCentersVisibleTo(admin, "pg wc 1", 0);
        assertThat(hits.getTotalElements()).isEqualTo(10); // 10 to 19
    }

    @Test
    void negativePageIsTheFirstPageAndAPagePastTheEndIsEmpty() {
        assertThat(scope.workCentersVisibleTo(admin, "", -3).getContent()).hasSize(3);
        Page<WorkCenter> beyond = scope.workCentersVisibleTo(admin, "", 99);
        assertThat(beyond.getContent()).isEmpty();
        assertThat(beyond.getTotalElements()).isEqualTo(3);
    }

    // ---- dropdown ----
    @Test
    void departmentDropdownIsCappedAndOnlyForOrgWideUsers() {
        for (int i = 1; i <= 205; i++) {
            org.createDepartment(demo, "Bulk Dept " + String.format("%03d", i));
        }
        List<Option> options = scope.departmentOptionsFor(admin);
        assertThat(options).hasSize(Paging.DROPDOWN_LIMIT);
        assertThat(options.get(0).name()).isEqualTo("Bulk Dept 001");
        assertThat(options).allMatch(o -> o.id() != null);
        assertThat(scope.departmentOptionsFor(manager)).isEmpty();
        assertThat(scope.departmentOptionsFor(tech)).isEmpty();
    }

    @Test
    void departmentDropdownNeverListsAnotherBusiness() {
        assertThat(scope.departmentOptionsFor(admin)).extracting(Option::name)
                .containsExactly("Facilities", "Shop Floor");
    }
}
