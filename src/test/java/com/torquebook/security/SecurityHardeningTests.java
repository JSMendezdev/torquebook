package com.torquebook.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Security review 2 (2026-12-11), through the real filter chain. This class has its own
 * application context with a low per-address limit, so it cannot disturb the other tests.
 * Each test uses its own made-up network address for the same reason.
 */
@SpringBootTest(properties = "torquebook.login.max-failures-per-address=4")
@AutoConfigureMockMvc
@Transactional
class SecurityHardeningTests {

    private static final String PASSWORD = "local-test-only-pw";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired LoginAttempts attempts;

    @BeforeEach
    void accounts() {
        AppUser admin = users.findByUsername("demo.admin").orElseThrow();
        for (String name : new String[] {"spray.one", "spray.two", "spray.three", "spray.four", "spray.five"}) {
            users.save(new AppUser(admin.getBusiness(), name, encoder.encode(PASSWORD), name, Role.TECHNICIAN));
            attempts.recordSuccess(name);
        }
    }

    private static RequestPostProcessor from(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    /** The login form, posted from the given network address. */
    private ResultActions login(String username, String password, String address) throws Exception {
        return mvc.perform(post("/login").with(csrf()).with(from(address))
                .param("username", username).param("password", password));
    }

    // ---- S1: password spraying ----

    @Test
    void oneWrongPasswordForEachOfManyUsernamesBlocksTheAddressNotTheAccounts() throws Exception {
        // Four different usernames, one guess each: no username comes near its own limit of 5.
        for (String name : new String[] {"spray.one", "spray.two", "spray.three", "spray.four"}) {
            login(name, "Winter2026!x", "203.0.113.10")
                    .andExpect(unauthenticated()).andExpect(redirectedUrl("/login?error"));
            assertThat(attempts.isLocked(name)).isFalse();
        }
        // The address is now refused, even with a correct password, and with the same answer.
        login("spray.five", PASSWORD, "203.0.113.10")
                .andExpect(unauthenticated()).andExpect(redirectedUrl("/login?error"));
        // Somebody else, from another address, logs in to the same account as usual.
        login("spray.five", PASSWORD, "203.0.113.11")
                .andExpect(authenticated().withUsername("spray.five"));
    }

    @Test
    void aSuccessfulLoginDoesNotResetTheCountForTheAddress() throws Exception {
        for (int i = 0; i < 3; i++) {
            login("spray.one", "wrong-" + i, "203.0.113.20")
                    .andExpect(unauthenticated());
        }
        login("spray.two", PASSWORD, "203.0.113.20")
                .andExpect(authenticated());
        login("spray.three", "wrong", "203.0.113.20")
                .andExpect(unauthenticated());                       // the fourth failure
        login("spray.two", PASSWORD, "203.0.113.20")
                .andExpect(unauthenticated()).andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void theLoginPageItselfStaysReachableForABlockedAddress() throws Exception {
        for (int i = 0; i < 4; i++) {
            login("no.such.user", "x" + i, "203.0.113.30");
        }
        mvc.perform(get("/login").with(from("203.0.113.30"))).andExpect(status().isOk());
    }

    // ---- S3: a huge page number ----

    @Test
    @WithUserDetails("demo.admin")
    void aHugePageNumberShowsAnEmptyPageInsteadOfAServerError() throws Exception {
        for (String path : new String[] {"/tasks", "/equipment", "/task-cards", "/history", "/admin/users",
                "/admin/audit", "/org/departments", "/org/work-centers", "/org/people"}) {
            mvc.perform(get(path).param("page", "999999999")).andExpect(status().isOk());
            mvc.perform(get(path).param("page", String.valueOf(Integer.MAX_VALUE))).andExpect(status().isOk());
        }
    }

    // ---- S4: guessing the current password on the change-password page ----

    @Test
    @WithUserDetails("demo.tech.bayb")
    void wrongCurrentPasswordsAreCountedAndThenEvenTheRightOneIsRefusedForAWhile() throws Exception {
        try {
            for (int i = 0; i < LoginAttempts.MAX_FAILURES; i++) {
                mvc.perform(post("/account/password").with(csrf()).param("currentPassword", "guess-" + i)
                                .param("newPassword", "a-brand-new-secret-1").param("confirmPassword", "a-brand-new-secret-1"))
                        .andExpect(status().isOk()).andExpect(content().string(containsString("Current password is not correct.")));
            }
            mvc.perform(post("/account/password").with(csrf()).param("currentPassword", "demo-only-tech-bayb-pw")
                            .param("newPassword", "a-brand-new-secret-1").param("confirmPassword", "a-brand-new-secret-1"))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Too many wrong attempts.")));
            assertThat(encoder.matches("demo-only-tech-bayb-pw",
                    users.findByUsername("demo.tech.bayb").orElseThrow().getPasswordHash())).isTrue();
        } finally {
            attempts.recordSuccess("demo.tech.bayb");
        }
    }

    // ---- S5: response headers ----

    @Test
    void theResponseHeadersForbidInlineStylesAndUnneededBrowserFeatures() throws Exception {
        mvc.perform(get("/login")).andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", containsString("style-src 'self';")))
                .andExpect(header().string("Content-Security-Policy", not(containsString("unsafe"))))
                .andExpect(header().string("Content-Security-Policy", containsString("script-src 'none'")))
                .andExpect(header().string("Permissions-Policy", containsString("camera=()")))
                .andExpect(header().string("Cross-Origin-Opener-Policy", "same-origin"));
    }
}
