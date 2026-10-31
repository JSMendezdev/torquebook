package com.torquebook.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;

/** @WithUserDetails loads the real stored account, so authorities come from the database role. */
@SpringBootTest
@AutoConfigureMockMvc
class AdminPlaceholderTests {

    @Autowired MockMvc mvc;

    @Test
    @WithUserDetails("demo.admin")
    void administratorMaySeePlaceholder() throws Exception {
        mvc.perform(get("/admin/placeholder"))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("placeholder")));
    }

    @Test
    @WithUserDetails("demo.tech")
    void technicianIsDenied() throws Exception {
        mvc.perform(get("/admin/placeholder")).andExpect(status().isForbidden());
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void supervisorIsDenied() throws Exception {
        mvc.perform(get("/admin/placeholder")).andExpect(status().isForbidden());
    }

    @Test
    @WithUserDetails("demo.manager")
    void departmentManagerIsDenied() throws Exception {
        mvc.perform(get("/admin/placeholder")).andExpect(status().isForbidden());
    }

    @Test
    @WithUserDetails("demo.tech")
    void clientCannotClaimAHigherRole() throws Exception {
        mvc.perform(get("/admin/placeholder")
                        .param("role", "ADMINISTRATOR")
                        .header("X-Role", "ADMINISTRATOR"))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousUserIsSentToLogin() throws Exception {
        mvc.perform(get("/admin/placeholder"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @WithUserDetails("demo.tech")
    void dashboardListsOnlyTechnicianPermissions() throws Exception {
        mvc.perform(get("/dashboard"))
                .andExpect(content().string(Matchers.containsString("Record completed maintenance")))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Manage user accounts"))));
    }
}
