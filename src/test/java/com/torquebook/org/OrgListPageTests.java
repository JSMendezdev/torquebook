package com.torquebook.org;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Department;
import com.torquebook.domain.Role;
import com.torquebook.domain.WorkCenter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** The organization pages through the web layer: who sees what, paging, and search. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OrgListPageTests {

    @Autowired MockMvc mvc;
    @Autowired OrgService org;
    @Autowired AppUserRepository users;
    @Autowired BusinessRepository businesses;

    Business demo;

    @BeforeEach
    void addAnotherBusiness() {
        demo = users.findByUsername("demo.admin").orElseThrow().getBusiness();
        Business other = businesses.save(new Business("Other Co"));
        Department fd = org.createDepartment(other, "Foreign Dept");
        WorkCenter fw = org.createWorkCenter(other, fd, "Foreign WC");
        users.save(new AppUser(other, "foreign.user", "h", "Foreign Person", Role.TECHNICIAN, fd, fw));
    }

    private void thirtyWorkCenters() {
        Department d = org.createDepartment(demo, "Paging Dept");
        for (int i = 1; i <= 30; i++) {
            org.createWorkCenter(demo, d, "PG WC " + String.format("%02d", i));
        }
    }

    // ---- Administrator ----
    @Test
    @WithUserDetails("demo.admin")
    void adminSeesMenuAndWholeBusinessButNeverAnotherBusiness() throws Exception {
        mvc.perform(get("/org")).andExpect(status().isOk())
                .andExpect(content().string(containsString("/org/departments")))
                .andExpect(content().string(containsString("/org/work-centers")))
                .andExpect(content().string(containsString("/org/people")));
        mvc.perform(get("/org/departments")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Shop Floor")))
                .andExpect(content().string(containsString("Facilities")))
                .andExpect(content().string(containsString("Create department")))
                .andExpect(content().string(not(containsString("Foreign"))));
        mvc.perform(get("/org/work-centers")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Building Systems (Facilities)")))
                .andExpect(content().string(containsString("Create work center")))
                .andExpect(content().string(not(containsString("Foreign"))));
        mvc.perform(get("/org/people")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Alex Admin")))
                .andExpect(content().string(containsString("Taylor Technician")))
                .andExpect(content().string(not(containsString("Foreign"))));
    }

    // ---- Department Manager ----
    @Test
    @WithUserDetails("demo.manager")
    void managerPagesShowOwnDepartmentOnlyAndNoCreateForms() throws Exception {
        mvc.perform(get("/org/departments")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Shop Floor")))
                .andExpect(content().string(not(containsString("Facilities"))))
                .andExpect(content().string(not(containsString("Create department"))));
        mvc.perform(get("/org/work-centers")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Bay A")))
                .andExpect(content().string(containsString("Bay B")))
                .andExpect(content().string(not(containsString("Building Systems"))))
                .andExpect(content().string(not(containsString("Create work center"))));
        mvc.perform(get("/org/people")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Morgan Manager")))
                .andExpect(content().string(containsString("Sam Supervisor")))
                .andExpect(content().string(not(containsString("Alex Admin"))))
                .andExpect(content().string(not(containsString("Foreign"))));
    }

    @Test
    @WithUserDetails("demo.manager")
    void managerSearchForAnotherDepartmentFindsNothing() throws Exception {
        mvc.perform(get("/org/departments").param("q", "Facilities")).andExpect(status().isOk())
                .andExpect(content().string(containsString("No results.")))
                .andExpect(content().string(not(containsString("<li>Facilities</li>"))));
        mvc.perform(get("/org/work-centers").param("q", "Building")).andExpect(status().isOk())
                .andExpect(content().string(containsString("No results.")));
    }

    // ---- Supervisor ----
    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorPagesShowOwnWorkCenterOnly() throws Exception {
        mvc.perform(get("/org/departments")).andExpect(status().isOk())
                .andExpect(content().string(containsString("No results.")))
                .andExpect(content().string(not(containsString("Shop Floor"))));
        mvc.perform(get("/org/work-centers")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Bay A")))
                .andExpect(content().string(not(containsString("Bay B"))));
        mvc.perform(get("/org/people")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Sam Supervisor")))
                .andExpect(content().string(containsString("Taylor Technician")))
                .andExpect(content().string(not(containsString("Morgan Manager"))));
    }

    // ---- Technician and anonymous ----
    @ParameterizedTest
    @ValueSource(strings = {"/org", "/org/departments", "/org/work-centers", "/org/people"})
    @WithUserDetails("demo.tech")
    void technicianIsForbiddenOnEveryOrgPage(String url) throws Exception {
        mvc.perform(get(url)).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/org", "/org/departments", "/org/work-centers", "/org/people"})
    void anonymousIsSentToLogin(String url) throws Exception {
        mvc.perform(get(url)).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
    }

    // ---- paging and search in the page ----
    @Test
    @WithUserDetails("demo.admin")
    void longListsShowOnePageWithNextAndPreviousLinks() throws Exception {
        thirtyWorkCenters();
        mvc.perform(get("/org/work-centers")).andExpect(status().isOk())
                .andExpect(content().string(containsString("of <span>2</span>")))
                .andExpect(content().string(containsString("(<span>33</span> total)")))
                .andExpect(content().string(containsString("PG WC 22")))
                .andExpect(content().string(not(containsString("PG WC 23"))))
                .andExpect(content().string(containsString(">Next</a>")))
                .andExpect(content().string(not(containsString(">Previous</a>"))));
        mvc.perform(get("/org/work-centers").param("page", "1")).andExpect(status().isOk())
                .andExpect(content().string(containsString("PG WC 23")))
                .andExpect(content().string(containsString("PG WC 30")))
                .andExpect(content().string(not(containsString("PG WC 22"))))
                .andExpect(content().string(containsString(">Previous</a>")))
                .andExpect(content().string(not(containsString(">Next</a>"))));
    }

    @Test
    @WithUserDetails("demo.admin")
    void searchNarrowsTheListAndLinksKeepTheSearch() throws Exception {
        thirtyWorkCenters();
        mvc.perform(get("/org/work-centers").param("q", "pg wc")).andExpect(status().isOk())
                .andExpect(content().string(containsString("(<span>30</span> total)")))
                .andExpect(content().string(not(containsString("Bay A"))))
                .andExpect(content().string(containsString("value=\"pg wc\"")))
                .andExpect(content().string(containsString("/org/work-centers?q=pg%20wc&amp;page=1")));
    }

    @Test
    @WithUserDetails("demo.admin")
    void searchTextIsShownEscapedNotAsHtml() throws Exception {
        mvc.perform(get("/org/departments").param("q", "<script>alert(1)</script>"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("<script>alert(1)</script>"))))
                .andExpect(content().string(containsString("&lt;script&gt;")));
    }

    @Test
    @WithUserDetails("demo.admin")
    void oddPageNumbersAreHandled() throws Exception {
        mvc.perform(get("/org/departments").param("page", "-5")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Shop Floor")));
        mvc.perform(get("/org/departments").param("page", "9999")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("<li>Shop Floor</li>"))));
        mvc.perform(get("/org/departments").param("page", "abc")).andExpect(status().isBadRequest());
    }
}
