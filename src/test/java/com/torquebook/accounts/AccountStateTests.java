package com.torquebook.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.AppUser;
import com.torquebook.equipment.EquipmentTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithUserDetails;

/**
 * Step 9: a login session is compared with the stored account on every request, the forced
 * change of a temporary password, and the "change password" page. Rolled back after each test.
 */
class AccountStateTests extends EquipmentTestBase {

    private static final String TEMP = "temporary-pass-1";
    private static final String OWN = "my-own-secret-9";

    @Autowired UserAccountService accounts;
    @Autowired UserDetailsService logins;
    @Autowired PasswordEncoder encoder;

    private AppUser newTech(String username) {
        return accounts.create(admin, new UserInput(username, "New Tech", "TECHNICIAN", null, bayA.getId()), TEMP);
    }

    // ================= a session follows the stored account =================

    @Test
    void aDisabledPersonIsLoggedOutAtTheirNextClick() throws Exception {
        UserDetails oldSession = logins.loadUserByUsername("demo.tech");
        mvc.perform(get("/dashboard").with(user(oldSession))).andExpect(status().isOk());
        accounts.disable(admin, tech.getId());
        mvc.perform(get("/dashboard").with(user(oldSession))).andExpect(redirectedUrl("/login?changed"));
        mvc.perform(get("/tasks/mine").with(user(oldSession))).andExpect(redirectedUrl("/login?changed"));
        mvc.perform(post("/account/password").with(csrf()).with(user(oldSession)).param("currentPassword", "demo-only-tech-pw")
                .param("newPassword", OWN).param("confirmPassword", OWN)).andExpect(redirectedUrl("/login?changed"));
        assertThat(encoder.matches("demo-only-tech-pw", users.findByUsername("demo.tech").orElseThrow().getPasswordHash())).isTrue();
    }

    @Test
    void aDisabledPersonCannotLogInAndSeesTheOrdinaryMessage() throws Exception {
        accounts.disable(admin, tech.getId());
        mvc.perform(formLogin().user("demo.tech").password("demo-only-tech-pw"))
                .andExpect(unauthenticated()).andExpect(redirectedUrl("/login?error"));
        accounts.enable(admin, tech.getId());
        mvc.perform(formLogin().user("demo.tech").password("demo-only-tech-pw")).andExpect(authenticated());
    }

    @Test
    void aRoleChangeEndsTheOldSessionSoOldPermissionsCannotBeUsed() throws Exception {
        UserDetails oldSession = logins.loadUserByUsername("demo.supervisor");
        accounts.update(admin, supervisor.getId(), new UserInput("x", "Sam Supervisor", "TECHNICIAN", null, bayA.getId()));
        mvc.perform(get("/org").with(user(oldSession))).andExpect(redirectedUrl("/login?changed"));
        // After logging in again the session carries the new, smaller role.
        mvc.perform(get("/org").with(user(logins.loadUserByUsername("demo.supervisor")))).andExpect(status().isForbidden());
    }

    @Test
    void theLoginPageExplainsWhyTheSessionEnded() throws Exception {
        mvc.perform(get("/login").param("changed", "")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Your account was changed or disabled.")));
    }

    @Test
    void theUsernameBoxIgnoresCaseAndSurroundingSpaces() throws Exception {
        mvc.perform(formLogin().user("  Demo.Admin ").password("demo-only-admin-pw"))
                .andExpect(authenticated().withUsername("demo.admin"));
    }

    // ================= temporary passwords =================

    @Test
    void aNewAccountLogsInWithTheTemporaryPasswordAndMustReplaceItBeforeAnythingElse() throws Exception {
        newTech("fresh.tech");
        mvc.perform(formLogin().user("fresh.tech").password(TEMP)).andExpect(authenticated());
        var session = user(logins.loadUserByUsername("fresh.tech"));
        for (String url : new String[] {"/dashboard", "/tasks", "/tasks/mine", "/history", "/equipment"}) {
            mvc.perform(get(url).with(session)).andExpect(redirectedUrl("/account/password"));
        }
        mvc.perform(get("/account/password").with(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"must-change\"")));
        mvc.perform(post("/account/password").with(csrf()).with(session).param("currentPassword", TEMP)
                        .param("newPassword", OWN).param("confirmPassword", OWN))
                .andExpect(redirectedUrl("/dashboard")).andExpect(flash().attribute("message", "Password changed."));
        mvc.perform(get("/dashboard").with(session)).andExpect(status().isOk());
        mvc.perform(formLogin().user("fresh.tech").password(TEMP)).andExpect(unauthenticated());
        mvc.perform(formLogin().user("fresh.tech").password(OWN)).andExpect(authenticated());
    }

    @Test
    void afterAResetTheOldPasswordStopsWorkingAndCannotBeUsedToSetANewOne() throws Exception {
        var oldSession = user(logins.loadUserByUsername("demo.tech"));
        accounts.resetPassword(admin, tech.getId(), TEMP);
        mvc.perform(formLogin().user("demo.tech").password("demo-only-tech-pw")).andExpect(unauthenticated());
        mvc.perform(get("/tasks/mine").with(oldSession)).andExpect(redirectedUrl("/account/password"));
        // Someone holding only the old session does not know the temporary password.
        mvc.perform(post("/account/password").with(csrf()).with(oldSession).param("currentPassword", "demo-only-tech-pw")
                        .param("newPassword", OWN).param("confirmPassword", OWN))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Current password is not correct.")));
        assertThat(encoder.matches(TEMP, users.findByUsername("demo.tech").orElseThrow().getPasswordHash())).isTrue();
    }

    // ================= the change password page =================

    @Test
    void everyRoleCanOpenTheChangePasswordPage() throws Exception {
        for (String who : new String[] {"demo.admin", "demo.manager", "demo.supervisor", "demo.tech"}) {
            mvc.perform(get("/account/password").with(user(logins.loadUserByUsername(who)))).andExpect(status().isOk())
                    .andExpect(content().string(containsString("Change password")));
        }
    }

    @Test
    @WithUserDetails("demo.manager")
    void aRefusedChangeShowsTheReasonAndNeverEchoesAPassword() throws Exception {
        mvc.perform(post("/account/password").with(csrf()).param("currentPassword", "typed-wrong-current")
                        .param("newPassword", OWN).param("confirmPassword", OWN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Current password is not correct.")))
                .andExpect(content().string(not(containsString("typed-wrong-current"))))
                .andExpect(content().string(not(containsString(OWN))));
        mvc.perform(post("/account/password").with(csrf()).param("currentPassword", "demo-only-manager-pw")
                        .param("newPassword", OWN).param("confirmPassword", "different-one-9"))
                .andExpect(content().string(containsString("The two new passwords do not match.")));
        mvc.perform(post("/account/password").with(csrf()).param("currentPassword", "demo-only-manager-pw")
                        .param("newPassword", "short").param("confirmPassword", "short"))
                .andExpect(content().string(containsString("Password must be at least 10 characters.")));
        mvc.perform(post("/account/password").with(csrf()))
                .andExpect(content().string(containsString("Current password is not correct.")));
        assertThat(encoder.matches("demo-only-manager-pw", users.findByUsername("demo.manager").orElseThrow().getPasswordHash())).isTrue();
    }

    @Test
    @WithUserDetails("demo.manager")
    void theFormChangesOnlyTheLoggedInAccountWhateverElseIsSent() throws Exception {
        mvc.perform(post("/account/password").with(csrf()).param("currentPassword", "demo-only-manager-pw")
                        .param("newPassword", OWN).param("confirmPassword", OWN)
                        .param("username", "demo.admin").param("id", admin.getId().toString()))
                .andExpect(redirectedUrl("/dashboard"));
        assertThat(encoder.matches(OWN, users.findByUsername("demo.manager").orElseThrow().getPasswordHash())).isTrue();
        assertThat(encoder.matches("demo-only-admin-pw", users.findByUsername("demo.admin").orElseThrow().getPasswordHash())).isTrue();
    }

    @Test
    void changePasswordNeedsALoginAndACsrfToken() throws Exception {
        mvc.perform(get("/account/password")).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/account/password").with(user(logins.loadUserByUsername("demo.tech")))
                .param("currentPassword", "demo-only-tech-pw").param("newPassword", OWN).param("confirmPassword", OWN))
                .andExpect(status().isForbidden());
        assertThat(encoder.matches("demo-only-tech-pw", users.findByUsername("demo.tech").orElseThrow().getPasswordHash())).isTrue();
    }

    // ================= a password change ends the account's other sessions =================

    /** Logs in through the real login form and returns that browser's session. */
    private MockHttpSession browser(String username, String password) throws Exception {
        return (MockHttpSession) mvc.perform(formLogin().user(username).password(password))
                .andExpect(authenticated()).andReturn().getRequest().getSession();
    }

    @Test
    void changingYourPasswordKeepsThisBrowserAndLogsOutEveryOtherOne() throws Exception {
        MockHttpSession mine = browser("demo.tech", "demo-only-tech-pw");
        MockHttpSession someoneElse = browser("demo.tech", "demo-only-tech-pw");   // e.g. whoever stole the password
        mvc.perform(get("/dashboard").session(someoneElse)).andExpect(status().isOk());
        mvc.perform(post("/account/password").with(csrf()).session(mine).param("currentPassword", "demo-only-tech-pw")
                .param("newPassword", OWN).param("confirmPassword", OWN)).andExpect(redirectedUrl("/dashboard"));
        mvc.perform(get("/dashboard").session(mine)).andExpect(status().isOk());
        mvc.perform(get("/dashboard").session(someoneElse)).andExpect(redirectedUrl("/login?changed"));
        assertThat(someoneElse.isInvalid()).isTrue();
    }

    @Test
    void anAdministratorsResetLogsThePersonOutEvenIfTheyNeverClickedSinceLoggingIn() throws Exception {
        MockHttpSession idle = browser("demo.tech", "demo-only-tech-pw");          // logged in, made no request yet
        MockHttpSession active = browser("demo.tech", "demo-only-tech-pw");
        mvc.perform(get("/tasks/mine").session(active)).andExpect(status().isOk());
        accounts.resetPassword(admin, tech.getId(), TEMP);
        mvc.perform(get("/tasks/mine").session(active)).andExpect(redirectedUrl("/login?changed"));
        mvc.perform(get("/tasks/mine").session(idle)).andExpect(redirectedUrl("/login?changed"));
        // Logging in again with the temporary password works, and leads to the forced change.
        MockHttpSession again = browser("demo.tech", TEMP);
        mvc.perform(get("/dashboard").session(again)).andExpect(redirectedUrl("/account/password"));
    }

    @Test
    void theCredentialsVersionGoesUpWithEveryPasswordChange() {
        int before = users.findByUsername("demo.tech").orElseThrow().getCredentialsVersion();
        accounts.resetPassword(admin, tech.getId(), TEMP);
        AppUser afterReset = users.findByUsername("demo.tech").orElseThrow();
        assertThat(afterReset.getCredentialsVersion()).isEqualTo(before + 1);
        accounts.changeOwnPassword(afterReset, TEMP, OWN, OWN);
        assertThat(users.findByUsername("demo.tech").orElseThrow().getCredentialsVersion()).isEqualTo(before + 2);
        // Changing the name or role is not a password change.
        accounts.update(admin, tech.getId(), new UserInput("x", "Renamed", "TECHNICIAN", null, bayA.getId()));
        assertThat(users.findByUsername("demo.tech").orElseThrow().getCredentialsVersion()).isEqualTo(before + 2);
    }
}
