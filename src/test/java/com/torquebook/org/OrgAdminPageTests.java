package com.torquebook.org;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Department;
import com.torquebook.domain.DepartmentRepository;
import com.torquebook.domain.WorkCenterRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Creating departments and work centers through the web layer. Rolled back after each test. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OrgAdminPageTests {

    @Autowired MockMvc mvc;
    @Autowired DepartmentRepository departments;
    @Autowired WorkCenterRepository workCenters;
    @Autowired BusinessRepository businesses;
    @Autowired AppUserRepository users;
    @Autowired OrgService org;

    private Business myBusiness() {
        return users.findByUsername("demo.admin").orElseThrow().getBusiness();
    }

    private boolean departmentExists(String name) {
        return departments.existsByBusinessAndNameKey(myBusiness(), NameRules.key(name));
    }

    private Long deptId(String name) {
        return departments.findByBusinessAndNameKey(myBusiness(), NameRules.key(name)).orElseThrow().getId();
    }

    @Test
    @WithUserDetails("demo.admin")
    void adminCreatesDepartmentAndNameIsTrimmed() throws Exception {
        mvc.perform(post("/org/departments").with(csrf()).param("name", "  Paint Shop  "))
                .andExpect(redirectedUrl("/org/departments"))
                .andExpect(flash().attribute("message", "Department \"Paint Shop\" created."));
        assertThat(departmentExists("Paint Shop")).isTrue();
    }

    @Test
    @WithUserDetails("demo.admin")
    void emptyAndWhitespaceDepartmentNamesAreRejected() throws Exception {
        long before = departments.count();
        for (String bad : new String[] {"", "   "}) {
            mvc.perform(post("/org/departments").with(csrf()).param("name", bad))
                    .andExpect(flash().attribute("error", "Name is required."));
        }
        assertThat(departments.count()).isEqualTo(before);
    }

    @Test
    @WithUserDetails("demo.admin")
    void tooLongDepartmentNameIsRejected() throws Exception {
        mvc.perform(post("/org/departments").with(csrf()).param("name", "x".repeat(101)))
                .andExpect(flash().attribute("error", "Name must be 100 characters or fewer."));
    }

    @Test
    @WithUserDetails("demo.admin")
    void duplicateDepartmentNameIgnoringCaseIsRejected() throws Exception {
        long before = departments.count();
        mvc.perform(post("/org/departments").with(csrf()).param("name", " shop FLOOR "))
                .andExpect(flash().attributeExists("error"));
        assertThat(departments.count()).isEqualTo(before);
    }

    @Test
    @WithUserDetails("demo.admin")
    void adminCreatesWorkCenter() throws Exception {
        mvc.perform(post("/org/work-centers").with(csrf())
                        .param("name", " Bay C ").param("departmentId", deptId("Shop Floor").toString()))
                .andExpect(redirectedUrl("/org/work-centers"))
                .andExpect(flash().attribute("message", "Work center \"Bay C\" created."));
        assertThat(workCenters.existsByBusinessAndNameKey(myBusiness(), "bay c")).isTrue();
    }

    @Test
    @WithUserDetails("demo.admin")
    void workCenterNameRulesApply() throws Exception {
        String id = deptId("Shop Floor").toString();
        mvc.perform(post("/org/work-centers").with(csrf()).param("name", "  ").param("departmentId", id))
                .andExpect(flash().attribute("error", "Name is required."));
        mvc.perform(post("/org/work-centers").with(csrf()).param("name", "x".repeat(101)).param("departmentId", id))
                .andExpect(flash().attribute("error", "Name must be 100 characters or fewer."));
        mvc.perform(post("/org/work-centers").with(csrf()).param("name", "BAY a").param("departmentId", id))
                .andExpect(flash().attributeExists("error"));
    }

    @Test
    @WithUserDetails("demo.admin")
    void workCenterInAnotherBusinessDepartmentIsRejected() throws Exception {
        Business other = businesses.save(new Business("Other Co"));
        Department foreign = org.createDepartment(other, "Foreign");
        long before = workCenters.count();
        mvc.perform(post("/org/work-centers").with(csrf())
                        .param("name", "Sneaky").param("departmentId", foreign.getId().toString()))
                .andExpect(flash().attribute("error", "Choose a department from your business."));
        assertThat(workCenters.count()).isEqualTo(before);
    }

    @Test
    @WithUserDetails("demo.admin")
    void workCenterWithUnknownOrMissingDepartmentIdIsRejected() throws Exception {
        long before = workCenters.count();
        mvc.perform(post("/org/work-centers").with(csrf()).param("name", "Ghost").param("departmentId", "999999"))
                .andExpect(flash().attribute("error", "Choose a department from your business."));
        mvc.perform(post("/org/work-centers").with(csrf()).param("name", "Ghost"))
                .andExpect(flash().attribute("error", "Choose a department from your business."));
        assertThat(workCenters.count()).isEqualTo(before);
    }

    /** A non-admin sending ANY department id (own, another department's, another business's) is refused. */
    private void deniedForEveryDepartmentId() throws Exception {
        Business other = businesses.save(new Business("Other Co 3"));
        Department foreign = org.createDepartment(other, "Foreign 3");
        long before = workCenters.count();
        for (Long id : new Long[] {deptId("Shop Floor"), deptId("Facilities"), foreign.getId()}) {
            mvc.perform(post("/org/work-centers").with(csrf())
                            .param("name", "Sneaky").param("departmentId", id.toString()))
                    .andExpect(status().isForbidden());
        }
        assertThat(workCenters.count()).isEqualTo(before);
    }

    @Test
    @WithUserDetails("demo.manager")
    void managerCannotCreateWorkCenterInOwnOtherOrForeignDepartment() throws Exception { deniedForEveryDepartmentId(); }

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorCannotCreateWorkCenterInOwnOtherOrForeignDepartment() throws Exception { deniedForEveryDepartmentId(); }

    @Test
    @WithUserDetails("demo.tech")
    void technicianCannotCreateWorkCenterInOwnOtherOrForeignDepartment() throws Exception { deniedForEveryDepartmentId(); }

    @Test
    @WithUserDetails("demo.manager")
    void departmentManagerCannotCreateDepartmentOrWorkCenter() throws Exception { denied(); }

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorCannotCreateDepartmentOrWorkCenter() throws Exception { denied(); }

    @Test
    @WithUserDetails("demo.tech")
    void technicianCannotCreateDepartmentOrWorkCenter() throws Exception { denied(); }

    private void denied() throws Exception {
        mvc.perform(post("/org/departments").with(csrf()).param("name", "Nope"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/org/work-centers").with(csrf()).param("name", "Nope")
                        .param("departmentId", deptId("Shop Floor").toString()))
                .andExpect(status().isForbidden());
        assertThat(departmentExists("Nope")).isFalse();
    }

    @Test
    @WithUserDetails("demo.admin")
    void postWithoutCsrfTokenIsRejected() throws Exception {
        mvc.perform(post("/org/departments").param("name", "NoToken"))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousCannotCreate() throws Exception {
        mvc.perform(post("/org/departments").with(csrf()).param("name", "Anon"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }
}
