package com.torquebook.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.logout;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class LoginMessageTests {

    private static final String ERROR = "Incorrect username or password.";

    @Autowired MockMvc mvc;

    /** Fails a login, follows the redirect, and returns the login page HTML. */
    private String pageAfterFailedLogin(String user, String password) throws Exception {
        MvcResult failed = mvc.perform(formLogin().user(user).password(password)).andReturn();
        String target = failed.getResponse().getRedirectedUrl();
        return mvc.perform(get(target)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void wrongPasswordShowsGenericError() throws Exception {
        String page = pageAfterFailedLogin("demo.admin", "wrong");
        org.assertj.core.api.Assertions.assertThat(page).contains(ERROR);
    }

    @Test
    void unknownUsernameShowsTheSameError() throws Exception {
        String page = pageAfterFailedLogin("nobody", "wrong");
        org.assertj.core.api.Assertions.assertThat(page).contains(ERROR);
    }

    @Test
    void errorTextIsIdenticalForWrongPasswordAndUnknownUser() throws Exception {
        String known = pageAfterFailedLogin("demo.admin", "wrong");
        String unknown = pageAfterFailedLogin("nobody", "wrong");
        // The form contains a random CSRF token that differs on every request; ignore it.
        String csrf = "name=\"_csrf\" value=\"[^\"]*\"";
        org.assertj.core.api.Assertions.assertThat(known.replaceAll(csrf, ""))
                .isEqualTo(unknown.replaceAll(csrf, ""));
    }

    @Test
    void loginPageShowsNoErrorByDefault() throws Exception {
        mvc.perform(get("/login")).andExpect(status().isOk())
                .andExpect(content().string(Matchers.not(Matchers.containsString(ERROR))));
    }

    @Test
    void logoutShowsLoggedOutMessage() throws Exception {
        String target = mvc.perform(logout()).andReturn().getResponse().getRedirectedUrl();
        mvc.perform(get(target)).andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("You have been logged out.")));
    }
}
