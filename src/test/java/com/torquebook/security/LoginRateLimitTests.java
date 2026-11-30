package com.torquebook.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Security review C1, through the real login form and Spring Security's filter chain.
 * It uses its own accounts (rolled back afterwards) so locking them cannot disturb the tests
 * that log in as the demo users.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LoginRateLimitTests {

    private static final String PASSWORD = "local-test-only-pw";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired LoginAttempts attempts;

    @BeforeEach
    void twoAccounts() {
        AppUser admin = users.findByUsername("demo.admin").orElseThrow();
        users.save(new AppUser(admin.getBusiness(), "lock.test", encoder.encode(PASSWORD), "Lock Test", Role.TECHNICIAN));
        users.save(new AppUser(admin.getBusiness(), "lock.other", encoder.encode(PASSWORD), "Lock Other", Role.TECHNICIAN));
    }

    @AfterEach
    void forget() {
        for (String u : new String[] {"lock.test", "lock.other", "no.such.user"}) attempts.recordSuccess(u);
    }

    private void wrong(String user, int times) throws Exception {
        for (int i = 0; i < times; i++) {
            mvc.perform(formLogin().user(user).password("wrong-" + i))
                    .andExpect(unauthenticated()).andExpect(redirectedUrl("/login?error"));
        }
    }

    @Test
    void afterFiveWrongPasswordsEvenTheRightOneIsRefusedWithTheSameMessage() throws Exception {
        wrong("lock.test", 5);
        mvc.perform(formLogin().user("lock.test").password(PASSWORD))
                .andExpect(unauthenticated()).andExpect(redirectedUrl("/login?error"));   // same page as a wrong password
        mvc.perform(formLogin().user("lock.other").password(PASSWORD))
                .andExpect(authenticated());                                          // others are not affected
    }

    @Test
    void fourWrongPasswordsThenTheRightOneWorksAndResetsTheCount() throws Exception {
        wrong("lock.test", 4);
        mvc.perform(formLogin().user("lock.test").password(PASSWORD)).andExpect(authenticated())
                .andExpect(redirectedUrl("/dashboard"));
        wrong("lock.test", 4);
        mvc.perform(formLogin().user("lock.test").password(PASSWORD)).andExpect(authenticated());
    }

    @Test
    void unknownUsernamesBehaveExactlyLikeRealOnes() throws Exception {
        wrong("no.such.user", 6);   // same redirect every time: nothing reveals that the user does not exist
    }
}
