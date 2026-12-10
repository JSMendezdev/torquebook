package com.torquebook.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Role;
import com.torquebook.equipment.EquipmentTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Step 9: the user management pages, through the web layer. Rolled back after each test. */
class UserAdminPageTests extends EquipmentTestBase {

    private static final String PW = "temporary-pass-1";

    @Autowired PasswordEncoder encoder;
    @Autowired UserDetailsService logins;

    private MockHttpServletRequestBuilder createForm(String username, String name, String role) {
        return post("/admin/users").with(csrf()).param("username", username).param("displayName", name)
                .param("role", role).param("departmentId", "").param("workCenterId", bayA.getId().toString())
                .param("password", PW);
    }

    // ================= the pages =================

    @Test
    @WithUserDetails("demo.admin")
    void theListShowsOwnBusinessOnlyWithStatusAndASearch() throws Exception {
        mvc.perform(get("/admin/users")).andExpect(status().isOk())
                .andExpect(content().string(containsString("demo.supervisor")))
                .andExpect(content().string(containsString("Taylor Technician")))
                .andExpect(content().string(containsString("Active")))
                .andExpect(content().string(not(containsString("foreign.admin"))));
        mvc.perform(get("/admin/users").param("q", "morgan")).andExpect(status().isOk())
                .andExpect(content().string(containsString("demo.manager")))
                .andExpect(content().string(not(containsString("demo.supervisor"))));
    }

    @Test
    @WithUserDetails("demo.admin")
    void theNewFormOffersTheFourRolesAndOwnBusinessPlacesOnly() throws Exception {
        mvc.perform(get("/admin/users/new")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Department Manager")))
                .andExpect(content().string(containsString("Work Center Supervisor")))
                .andExpect(content().string(containsString("Bay A")))
                .andExpect(content().string(containsString("Facilities")))
                .andExpect(content().string(not(containsString("Foreign WC"))))
                .andExpect(content().string(not(containsString("Foreign Dept"))));
    }

    @Test
    @WithUserDetails("demo.admin")
    void adminCreatesAUserAndLandsOnTheirPage() throws Exception {
        mvc.perform(createForm("  Pat.Parts ", "  Pat Parts ", "TECHNICIAN"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("message",
                        "User \"pat.parts\" created. They must choose their own password at first login."));
        AppUser created = users.findByUsername("pat.parts").orElseThrow();
        assertThat(created.getDisplayName()).isEqualTo("Pat Parts");
        assertThat(created.getBusiness().getId()).isEqualTo(demo.getId());
        assertThat(created.isMustChangePassword()).isTrue();
        assertThat(encoder.matches(PW, created.getPasswordHash())).isTrue();
        mvc.perform(get("/admin/users/" + created.getId() + "/edit")).andExpect(status().isOk())
                .andExpect(content().string(containsString("pat.parts")))
                .andExpect(content().string(containsString("id=\"disable-form\"")))
                .andExpect(content().string(containsString("id=\"temporary-note\"")));
    }

    @Test
    @WithUserDetails("demo.admin")
    void aRefusedFormComesBackWithTheTypedTextButNeverThePassword() throws Exception {
        long before = users.count();
        mvc.perform(createForm("demo.admin", "Typed Name Kept", "TECHNICIAN")).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"error\"")))
                .andExpect(content().string(containsString("already in use")))
                .andExpect(content().string(containsString("Typed Name Kept")))
                .andExpect(content().string(not(containsString(PW))));
        mvc.perform(createForm("", "x", "TECHNICIAN")).andExpect(content().string(containsString("Username is required.")));
        mvc.perform(createForm("   ", "x", "TECHNICIAN")).andExpect(content().string(containsString("Username is required.")));
        mvc.perform(createForm("x".repeat(101), "x", "TECHNICIAN"))
                .andExpect(content().string(containsString("Username must be 100 characters or fewer.")));
        mvc.perform(createForm("ok.name", "", "TECHNICIAN")).andExpect(content().string(containsString("Name is required.")));
        mvc.perform(createForm("ok.name", "x".repeat(101), "TECHNICIAN"))
                .andExpect(content().string(containsString("Name must be 100 characters or fewer.")));
        mvc.perform(createForm("ok.name", "Ok", "EMPEROR")).andExpect(content().string(containsString("Choose a role from the list.")));
        mvc.perform(post("/admin/users").with(csrf()).param("username", "ok.name").param("displayName", "Ok")
                        .param("role", "TECHNICIAN").param("workCenterId", bayA.getId().toString()).param("password", "short"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Password must be at least 10 characters.")));
        assertThat(users.count()).isEqualTo(before);
    }

    @Test
    @WithUserDetails("demo.admin")
    void textIsEscapedSoANameCannotInjectHtml() throws Exception {
        mvc.perform(createForm("html.test", "<b>Bold</b>", "TECHNICIAN")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/admin/users").param("q", "html.test")).andExpect(status().isOk())
                .andExpect(content().string(containsString("&lt;b&gt;Bold&lt;/b&gt;")))
                .andExpect(content().string(not(containsString("<b>Bold</b>"))));
    }

    @Test
    @WithUserDetails("demo.admin")
    void aForeignWorkCenterIdIsRefused() throws Exception {
        mvc.perform(post("/admin/users").with(csrf()).param("username", "sneaky.user").param("displayName", "Sneaky")
                        .param("role", "TECHNICIAN").param("workCenterId", foreignWc.getId().toString()).param("password", PW))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Choose a work center from the list.")));
        assertThat(users.existsByUsername("sneaky.user")).isFalse();
    }

    @Test
    @WithUserDetails("demo.admin")
    void adminEditsDisablesEnablesAndResetsThePassword() throws Exception {
        Long id = tech.getId();
        String edit = "/admin/users/" + id + "/edit";
        mvc.perform(post("/admin/users/" + id).with(csrf()).param("displayName", "Taylor Changed")
                        .param("role", "TECHNICIAN").param("workCenterId", bayA.getId().toString()))
                .andExpect(redirectedUrl(edit)).andExpect(flash().attribute("message", "Changes saved."));
        assertThat(users.findByUsername("demo.tech").orElseThrow().getDisplayName()).isEqualTo("Taylor Changed");

        mvc.perform(post("/admin/users/" + id + "/disable").with(csrf()))
                .andExpect(redirectedUrl(edit)).andExpect(flash().attribute("message", "Account \"demo.tech\" disabled."));
        assertThat(users.findByUsername("demo.tech").orElseThrow().isEnabled()).isFalse();
        mvc.perform(get(edit)).andExpect(content().string(containsString("id=\"enable-form\"")))
                .andExpect(content().string(containsString("Disabled")));

        mvc.perform(post("/admin/users/" + id + "/enable").with(csrf()))
                .andExpect(redirectedUrl(edit)).andExpect(flash().attribute("message", "Account \"demo.tech\" enabled."));
        assertThat(users.findByUsername("demo.tech").orElseThrow().isEnabled()).isTrue();

        mvc.perform(post("/admin/users/" + id + "/password").with(csrf()).param("password", "short"))
                .andExpect(redirectedUrl(edit)).andExpect(flash().attribute("error", "Password must be at least 10 characters."));
        mvc.perform(post("/admin/users/" + id + "/password").with(csrf()).param("password", "brand-new-temp-1"))
                .andExpect(redirectedUrl(edit)).andExpect(flash().attributeExists("message"));
        AppUser after = users.findByUsername("demo.tech").orElseThrow();
        assertThat(encoder.matches("brand-new-temp-1", after.getPasswordHash())).isTrue();
        assertThat(after.isMustChangePassword()).isTrue();
    }

    @Test
    @WithUserDetails("demo.admin")
    void anEditThatBreaksARuleShowsTheFormAgain() throws Exception {
        mvc.perform(post("/admin/users/" + tech.getId()).with(csrf()).param("displayName", "   ")
                        .param("role", "TECHNICIAN").param("workCenterId", bayA.getId().toString()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Name is required.")));
        mvc.perform(post("/admin/users/" + tech.getId()).with(csrf()).param("displayName", "T")
                        .param("role", "DEPARTMENT_MANAGER"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Choose a department from the list.")));
        assertThat(users.findByUsername("demo.tech").orElseThrow().getRole()).isEqualTo(Role.TECHNICIAN);
    }

    @Test
    @WithUserDetails("demo.admin")
    void yourOwnPageHasNoDisableOrResetAndTheServerRefusesBoth() throws Exception {
        String edit = "/admin/users/" + admin.getId() + "/edit";
        mvc.perform(get(edit)).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"self-note\"")))
                .andExpect(content().string(not(containsString("id=\"disable-form\""))))
                .andExpect(content().string(not(containsString("id=\"reset-form\""))));
        mvc.perform(post("/admin/users/" + admin.getId() + "/disable").with(csrf()))
                .andExpect(flash().attribute("error", "You cannot disable your own account. Ask another Administrator."));
        mvc.perform(post("/admin/users/" + admin.getId() + "/password").with(csrf()).param("password", "brand-new-temp-1"))
                .andExpect(flash().attribute("error", "Use \"Change password\" for your own account."));
        mvc.perform(post("/admin/users/" + admin.getId()).with(csrf()).param("displayName", "Alex")
                        .param("role", "TECHNICIAN").param("workCenterId", bayA.getId().toString()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("You cannot change your own role.")));
        AppUser me = users.findByUsername("demo.admin").orElseThrow();
        assertThat(me.isEnabled()).isTrue();
        assertThat(me.getRole()).isEqualTo(Role.ADMINISTRATOR);
    }

    // ================= out of reach =================

    @Test
    @WithUserDetails("demo.admin")
    void anotherBusinessesAccountAndBadIdsAre404() throws Exception {
        Long foreign = users.findByUsername("foreign.admin").orElseThrow().getId();
        mvc.perform(get("/admin/users/" + foreign + "/edit")).andExpect(status().isNotFound());
        mvc.perform(post("/admin/users/" + foreign).with(csrf()).param("displayName", "Hacked")
                .param("role", "ADMINISTRATOR")).andExpect(status().isNotFound());
        mvc.perform(post("/admin/users/" + foreign + "/disable").with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/admin/users/" + foreign + "/enable").with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/admin/users/" + foreign + "/password").with(csrf()).param("password", PW))
                .andExpect(status().isNotFound());
        mvc.perform(get("/admin/users/999999999/edit")).andExpect(status().isNotFound());
        mvc.perform(get("/admin/users/abc/edit")).andExpect(status().isNotFound());
        AppUser untouched = users.findByUsername("foreign.admin").orElseThrow();
        assertThat(untouched.isEnabled()).isTrue();
        assertThat(untouched.getDisplayName()).isEqualTo("Foreign Admin");
    }

    @Test
    void everyOtherRoleGets403OnEveryUserManagementRoute() throws Exception {
        Long id = tech.getId();
        long before = users.count();
        for (String who : new String[] {"demo.manager", "demo.supervisor", "demo.tech"}) {
            var session = user(logins.loadUserByUsername(who));
            for (String url : new String[] {"/admin/users", "/admin/users/new", "/admin/users/" + id + "/edit"}) {
                mvc.perform(get(url).with(session)).andExpect(status().isForbidden());
            }
            mvc.perform(createForm("made.by." + who, "No", "ADMINISTRATOR").with(session)).andExpect(status().isForbidden());
            mvc.perform(post("/admin/users/" + id).with(csrf()).with(session).param("displayName", "No")
                    .param("role", "ADMINISTRATOR")).andExpect(status().isForbidden());
            for (String action : new String[] {"/disable", "/enable", "/password"}) {
                mvc.perform(post("/admin/users/" + id + action).with(csrf()).with(session).param("password", PW))
                        .andExpect(status().isForbidden());
            }
        }
        assertThat(users.count()).isEqualTo(before);
        AppUser untouched = users.findByUsername("demo.tech").orElseThrow();
        assertThat(untouched.isEnabled()).isTrue();
        assertThat(untouched.getRole()).isEqualTo(Role.TECHNICIAN);
    }

    @Test
    @WithUserDetails("demo.tech")
    void aTechnicianCannotMakeThemselvesAnAdministratorByPostingToTheirOwnId() throws Exception {
        mvc.perform(post("/admin/users/" + tech.getId()).with(csrf()).param("displayName", "Taylor")
                .param("role", "ADMINISTRATOR")).andExpect(status().isForbidden());
        assertThat(users.findByUsername("demo.tech").orElseThrow().getRole()).isEqualTo(Role.TECHNICIAN);
    }

    @Test
    @WithUserDetails("demo.admin")
    void postsWithoutACsrfTokenAreRefused() throws Exception {
        mvc.perform(post("/admin/users").param("username", "no.token").param("displayName", "No")
                .param("role", "TECHNICIAN").param("workCenterId", bayA.getId().toString()).param("password", PW))
                .andExpect(status().isForbidden());
        mvc.perform(post("/admin/users/" + tech.getId() + "/disable")).andExpect(status().isForbidden());
        assertThat(users.existsByUsername("no.token")).isFalse();
        assertThat(users.findByUsername("demo.tech").orElseThrow().isEnabled()).isTrue();
    }

    @Test
    void anonymousIsSentToTheLoginPage() throws Exception {
        mvc.perform(get("/admin/users")).andExpect(redirectedUrl("/login"));
        mvc.perform(createForm("anon.user", "Anon", "ADMINISTRATOR")).andExpect(redirectedUrl("/login"));
        assertThat(users.existsByUsername("anon.user")).isFalse();
    }
}
