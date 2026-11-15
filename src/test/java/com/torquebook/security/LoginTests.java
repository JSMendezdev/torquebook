package com.torquebook.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class LoginTests {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;

    @Test
    void administratorCanLogIn() throws Exception {
        mvc.perform(formLogin().user("demo.admin").password("demo-only-admin-pw"))
                .andExpect(authenticated().withRoles("ADMINISTRATOR"))
                .andExpect(redirectedUrl("/dashboard"));
    }

    @Test
    void technicianCanLogIn() throws Exception {
        mvc.perform(formLogin().user("demo.tech").password("demo-only-tech-pw"))
                .andExpect(authenticated().withRoles("TECHNICIAN"));
    }

    @Test
    void theTwoExtraDemoTechniciansCanLogIn() throws Exception {
        mvc.perform(formLogin().user("demo.tech.bayb").password("demo-only-tech-bayb-pw"))
                .andExpect(authenticated().withRoles("TECHNICIAN"));
        mvc.perform(formLogin().user("demo.tech.facilities").password("demo-only-tech-facilities-pw"))
                .andExpect(authenticated().withRoles("TECHNICIAN"));
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        mvc.perform(formLogin().user("demo.admin").password("wrong"))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void unknownUserIsRejected() throws Exception {
        mvc.perform(formLogin().user("nobody").password("whatever"))
                .andExpect(unauthenticated());
    }

    @Test
    void dashboardRequiresLogin() throws Exception {
        mvc.perform(get("/dashboard"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @WithUserDetails("demo.tech")
    void dashboardShowsRoleFromStoredAccount() throws Exception {
        mvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Technician")));
    }

    @Test
    void passwordsAreStoredHashed() {
        String stored = users.findByUsername("demo.admin").orElseThrow().getPasswordHash();
        assertThat(stored).startsWith("$2").doesNotContain("demo-only-admin-pw");
    }
}
