package com.torquebook.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.EquipmentRepository;
import org.hamcrest.Matcher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Part B3: one shared navigation header on every page a logged-in user sees. */
@SpringBootTest
@AutoConfigureMockMvc
class NavigationTests {

    private static final String DASHBOARD = "href=\"/dashboard\"";
    private static final String ORG = "href=\"/org\"";
    private static final String EQUIPMENT = "href=\"/equipment\"";
    private static final String ADMIN = "href=\"/admin/placeholder\"";
    private static final String LOGOUT_FORM = "<form action=\"/logout\" method=\"post\"";
    private static final String CSRF_FIELD = "name=\"_csrf\"";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired EquipmentRepository equipment;

    private ResultActions page(String url) throws Exception {
        return mvc.perform(get(url)).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"app-nav\"")));
    }

    private static Matcher<String> has(String s) { return containsString(s); }
    private static Matcher<String> lacks(String s) { return not(containsString(s)); }

    // ---- which links each role gets ----
    @Test
    @WithUserDetails("demo.admin")
    void administratorSeesEveryLink() throws Exception {
        page("/dashboard").andExpect(content().string(has(DASHBOARD)))
                .andExpect(content().string(has(ORG))).andExpect(content().string(has(EQUIPMENT)))
                .andExpect(content().string(has(ADMIN))).andExpect(content().string(has(LOGOUT_FORM)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/dashboard", "/org", "/equipment"})
    @WithUserDetails("demo.manager")
    void departmentManagerSeesOrganizationAndEquipmentButNotTheAdminLink(String url) throws Exception {
        page(url).andExpect(content().string(has(ORG))).andExpect(content().string(has(EQUIPMENT)))
                .andExpect(content().string(lacks(ADMIN))).andExpect(content().string(has(LOGOUT_FORM)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/dashboard", "/org/work-centers", "/equipment"})
    @WithUserDetails("demo.supervisor")
    void supervisorSeesOrganizationAndEquipmentButNotTheAdminLink(String url) throws Exception {
        page(url).andExpect(content().string(has(ORG))).andExpect(content().string(has(EQUIPMENT)))
                .andExpect(content().string(lacks(ADMIN))).andExpect(content().string(has(LOGOUT_FORM)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/dashboard", "/equipment"})
    @WithUserDetails("demo.tech")
    void technicianSeesEquipmentButNotOrganizationOrTheAdminLink(String url) throws Exception {
        page(url).andExpect(content().string(has(DASHBOARD))).andExpect(content().string(has(EQUIPMENT)))
                .andExpect(content().string(lacks(ORG))).andExpect(content().string(lacks(ADMIN)))
                .andExpect(content().string(has(LOGOUT_FORM)));
    }

    // ---- hiding a link is not the control: the server still refuses ----
    @Test
    @WithUserDetails("demo.manager")
    void hiddenAdminLinkStillReturns403WhenTypedByHand() throws Exception {
        mvc.perform(get("/admin/placeholder")).andExpect(status().isForbidden());
    }

    @Test
    @WithUserDetails("demo.tech")
    void hiddenOrganizationLinkStillReturns403WhenTypedByHand() throws Exception {
        mvc.perform(get("/org")).andExpect(status().isForbidden());
    }

    // ---- Log out on every authenticated page, as a CSRF-protected POST form ----
    @ParameterizedTest
    @ValueSource(strings = {"/dashboard", "/org", "/org/departments", "/org/work-centers",
            "/org/people", "/equipment", "/admin/placeholder"})
    @WithUserDetails("demo.admin")
    void everyPageHasTheHeaderWithALogOutFormAndCsrfToken(String url) throws Exception {
        page(url).andExpect(content().string(has(LOGOUT_FORM)))
                .andExpect(content().string(has(CSRF_FIELD)))
                .andExpect(content().string(has("Log out")))
                .andExpect(content().string(has("demo.admin")));
    }

    @Test
    @WithUserDetails("demo.admin")
    void equipmentDetailPageHasTheHeaderToo() throws Exception {
        Long id = equipment.findByBusinessAndCodeKey(
                users.findByUsername("demo.admin").orElseThrow().getBusiness(), "eq-001").orElseThrow().getId();
        page("/equipment/" + id).andExpect(content().string(has(LOGOUT_FORM)));
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void logOutWorksAfterVisitingAnInnerPage() throws Exception {
        page("/org/people").andExpect(content().string(has(LOGOUT_FORM)));
        mvc.perform(post("/logout").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?logout"))
                .andExpect(unauthenticated());
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void logOutWithoutTheCsrfTokenIsRefused() throws Exception {
        mvc.perform(post("/logout")).andExpect(status().isForbidden());
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void logOutIsNotAvailableAsAPlainLink() throws Exception {
        page("/dashboard").andExpect(content().string(lacks("href=\"/logout\"")));
    }

    // ---- the public login page has no application navigation ----
    @Test
    void loginPageHasNoAppNavigation() throws Exception {
        mvc.perform(get("/login")).andExpect(status().isOk())
                .andExpect(content().string(lacks("id=\"app-nav\"")))
                .andExpect(content().string(lacks("Log out")))
                .andExpect(content().string(lacks(EQUIPMENT)))
                .andExpect(content().string(lacks(ORG)))
                .andExpect(content().string(lacks(DASHBOARD)));
    }
}
