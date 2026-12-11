package com.torquebook.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Role;
import com.torquebook.equipment.EquipmentTestBase;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MvcResult;

/** Importing many accounts at once from pasted text. Rolled back after each test. */
class UserImportTests extends EquipmentTestBase {

    @Autowired UserImportService importer;
    @Autowired PasswordEncoder encoder;
    @Autowired EntityManager em;
    @Autowired UserDetailsService logins;

    private List<String> errorsOf(String text) {
        long before = users.count();
        UserImportException e = catchThrowableOfType(UserImportException.class, () -> importer.importUsers(admin, text));
        assertThat(e).as("the import should have been refused").isNotNull();
        assertThat(users.count()).as("nothing may be created by a refused import").isEqualTo(before);
        return e.getErrors();
    }

    // ================= what a good import does =================

    @Test
    void everyRoleIsCreatedInTheRightPlaceWithItsOwnTemporaryPassword() {
        List<ImportedUser> made = importer.importUsers(admin, """
                  Imp.Tech , Imp Technician ,  technician , bay a

                imp.super\tImp Supervisor\tWork Center Supervisor\tBay B
                imp.manager, Imp Manager, Department Manager, SHOP FLOOR
                imp.admin, Imp Admin, Administrator
                imp.admin2, Imp Admin Two, admin,
                """);
        assertThat(made).extracting(ImportedUser::username)
                .containsExactly("imp.tech", "imp.super", "imp.manager", "imp.admin", "imp.admin2");
        em.flush();
        em.clear();
        AppUser tech = users.findByUsername("imp.tech").orElseThrow();
        assertThat(tech.getDisplayName()).isEqualTo("Imp Technician");
        assertThat(tech.getRole()).isEqualTo(Role.TECHNICIAN);
        assertThat(tech.getWorkCenter().getId()).isEqualTo(bayA.getId());
        assertThat(tech.getDepartment().getId()).isEqualTo(bayA.getDepartment().getId());   // filled in by the server
        assertThat(tech.getBusiness().getId()).isEqualTo(demo.getId());
        assertThat(tech.isEnabled()).isTrue();
        assertThat(tech.isMustChangePassword()).isTrue();
        AppUser sup = users.findByUsername("imp.super").orElseThrow();
        assertThat(sup.getRole()).isEqualTo(Role.WORK_CENTER_SUPERVISOR);
        assertThat(sup.getWorkCenter().getId()).isEqualTo(bayB.getId());
        AppUser mgr = users.findByUsername("imp.manager").orElseThrow();
        assertThat(mgr.getRole()).isEqualTo(Role.DEPARTMENT_MANAGER);
        assertThat(mgr.getDepartment().getId()).isEqualTo(bayA.getDepartment().getId());
        assertThat(mgr.getWorkCenter()).isNull();
        assertThat(users.findByUsername("imp.admin").orElseThrow().getDepartment()).isNull();

        // Passwords: one each, all different, valid, stored only as a hash that matches.
        assertThat(made).extracting(ImportedUser::temporaryPassword).doesNotHaveDuplicates()
                .allSatisfy(p -> assertThat(p).hasSize(14).matches("[a-z2-9]+"));
        for (ImportedUser u : made) {
            AppUser stored = users.findByUsername(u.username()).orElseThrow();
            assertThat(stored.getPasswordHash()).startsWith("$2").doesNotContain(u.temporaryPassword());
            assertThat(encoder.matches(u.temporaryPassword(), stored.getPasswordHash())).isTrue();
        }
        assertThat(made.get(0).role()).isEqualTo("Technician");
        assertThat(made.get(0).place()).isEqualTo("Bay A");
        assertThat(made.get(3).place()).isEqualTo("-");
    }

    @Test
    void anImportedPersonCanLogInAndMustChangeThePasswordFirst() throws Exception {
        String password = importer.importUsers(admin, "imp.login, Imp Login, Technician, Bay A").get(0).temporaryPassword();
        em.flush();
        MvcResult login = mvc.perform(formLogin().user("imp.login").password(password))
                .andExpect(redirectedUrl("/dashboard")).andReturn();
        mvc.perform(get("/dashboard").session((MockHttpSession) login.getRequest().getSession()))
                .andExpect(redirectedUrl("/account/password"));
    }

    @Test
    void everyImportedAccountIsWrittenToTheAuditLog() {
        importer.importUsers(admin, "imp.one, One, Technician, Bay A\nimp.two, Two, Technician, Bay A");
        em.flush();
        List<String> lines = em.createQuery("select a.detail from AuditEvent a where a.detail like 'User imp.%'"
                + " and a.actorUsername = 'demo.admin' order by a.id", String.class).getResultList();
        assertThat(lines).containsExactly("User imp.one as TECHNICIAN (import).", "User imp.two as TECHNICIAN (import).");
    }

    // ================= every text rule, and all or nothing =================

    @Test
    void oneBadLineStopsTheWholeImportAndEveryProblemIsNamedByItsLine() {
        List<String> errors = errorsOf("""
                good.one, Good One, Technician, Bay A
                , No Username, Technician, Bay A
                has space, Bad Username, Technician, Bay A
                ab, Too Short, Technician, Bay A
                no.name,    , Technician, Bay A
                bad.role, Bad Role, Wizard, Bay A
                no.place, No Place, Technician
                wrong.place, Wrong Place, Technician, Bay Z
                mgr.wc, Manager With Work Center, Department Manager, Bay A
                admin.place, Admin With Place, Administrator, Bay A
                too, few
                a, b, c, d, e
                good.two, Good Two, Technician, Bay B
                """);
        assertThat(errors).containsExactly(
                "Line 2: Username is required.",
                "Line 3: Username may contain only letters, digits, dots, dashes and underscores, and must start with a letter or digit.",
                "Line 4: Username must be at least 3 characters.",
                "Line 5: Name is required.",
                "Line 6: Role must be Administrator, Department Manager, Supervisor or Technician.",
                "Line 7: A Technician needs a work center that exists.",
                "Line 8: A Technician needs a work center that exists; \"Bay Z\" was not found.",
                "Line 9: A Department Manager needs a department that exists; \"Bay A\" was not found.",
                "Line 10: An Administrator covers the whole business. Leave the last field empty.",
                "Line 11: Expected 4 fields (username, name, role, work center or department), found 2.",
                "Line 12: Expected 4 fields (username, name, role, work center or department), found 5.");
        assertThat(users.findByUsername("good.one")).isEmpty();
        assertThat(users.findByUsername("good.two")).isEmpty();
    }

    @Test
    void lengthLimitsAreEnforcedPerLine() {
        assertThat(errorsOf("x".repeat(101) + ", Name, Technician, Bay A"))
                .containsExactly("Line 1: Username must be 100 characters or fewer.");
        assertThat(errorsOf("long.name, " + "x".repeat(101) + ", Technician, Bay A"))
                .containsExactly("Line 1: Name must be 100 characters or fewer.");
        // Exactly 100 is allowed.
        assertThat(importer.importUsers(admin, "u".repeat(100) + ", " + "n".repeat(100) + ", Technician, Bay A")).hasSize(1);
    }

    @Test
    void duplicateUsernamesAreRefusedIgnoringCaseInTheListAndAgainstExistingAccounts() {
        assertThat(errorsOf("twin.user, First, Technician, Bay A\nTWIN.User, Second, Technician, Bay B"))
                .containsExactly("Line 2: Username \"twin.user\" appears more than once in this list.");
        assertThat(errorsOf("Demo.Tech, Copy, Technician, Bay A"))
                .containsExactly("Line 1: Username \"demo.tech\" is already in use.");
        // Usernames are unique across the whole installation, so another business's name is taken too.
        assertThat(errorsOf("foreign.admin, Copy, Technician, Bay A"))
                .containsExactly("Line 1: Username \"foreign.admin\" is already in use.");
    }

    @Test
    void anEmptyPasteAndAnOversizedPasteAreRefused() {
        assertThat(errorsOf("")).containsExactly("Paste at least one line.");
        assertThat(errorsOf("  \n\r\n \t ")).containsExactly("Paste at least one line.");
        assertThat(errorsOf(null)).containsExactly("Paste at least one line.");
        String tooMany = IntStream.rangeClosed(1, UserImportService.MAX_ROWS + 1)
                .mapToObj(i -> "big." + i + ", Big " + i + ", Technician, Bay A").collect(Collectors.joining("\n"));
        assertThat(errorsOf(tooMany)).containsExactly("At most 250 people can be imported at once."
                + " Split the list and import it in parts.");
    }

    @Test
    void aLongListOfProblemsIsCutShort() {
        String allBad = IntStream.rangeClosed(1, 40).mapToObj(i -> "bad." + i + ", Bad, Wizard, Bay A")
                .collect(Collectors.joining("\n"));
        List<String> errors = errorsOf(allBad);
        assertThat(errors).hasSize(26);
        assertThat(errors.get(25)).isEqualTo("... and 15 more lines with problems.");
    }

    // ================= who, and which business =================

    @Test
    void onlyTheAdministratorMayImport() {
        for (AppUser u : new AppUser[] {manager, supervisor, tech}) {
            assertThatThrownBy(() -> importer.importUsers(u, "sneak.in, Sneak, Administrator"))
                    .as(u.getUsername()).isInstanceOf(AccessDeniedException.class);
        }
        assertThat(users.findByUsername("sneak.in")).isEmpty();
    }

    @Test
    void placesAreLookedUpOnlyInsideTheCallersBusiness() {
        assertThat(errorsOf("cross.one, Cross, Technician, Foreign WC"))
                .containsExactly("Line 1: A Technician needs a work center that exists; \"Foreign WC\" was not found.");
        assertThat(errorsOf("cross.two, Cross, Department Manager, Foreign Dept"))
                .containsExactly("Line 1: A Department Manager needs a department that exists; \"Foreign Dept\" was not found.");
        AppUser foreignAdmin = users.findByUsername("foreign.admin").orElseThrow();
        List<ImportedUser> made = importer.importUsers(foreignAdmin, "their.tech, Their Tech, Technician, Foreign WC");
        assertThat(made).hasSize(1);
        assertThat(users.findByUsername("their.tech").orElseThrow().getBusiness().getId()).isEqualTo(otherBusiness.getId());
    }

    @Test
    void roleNamesAreReadTheWayPeopleWriteThem() {
        assertThat(UserImportService.role(" Technician ")).isEqualTo(Role.TECHNICIAN);
        assertThat(UserImportService.role("TECH")).isEqualTo(Role.TECHNICIAN);
        assertThat(UserImportService.role("supervisor")).isEqualTo(Role.WORK_CENTER_SUPERVISOR);
        assertThat(UserImportService.role("WORK_CENTER_SUPERVISOR")).isEqualTo(Role.WORK_CENTER_SUPERVISOR);
        assertThat(UserImportService.role("Dept. Manager")).isNotNull().isEqualTo(Role.DEPARTMENT_MANAGER);
        assertThat(UserImportService.role("Administrator")).isEqualTo(Role.ADMINISTRATOR);
        assertThatThrownBy(() -> UserImportService.role("")).isInstanceOf(AccountRuleException.class);
        assertThatThrownBy(() -> UserImportService.role(null)).isInstanceOf(AccountRuleException.class);
    }

    // ================= the pages =================

    @Test
    @WithUserDetails("demo.admin")
    void theAdministratorImportsFromThePageAndSeesThePasswordsOnce() throws Exception {
        mvc.perform(get("/admin/users")).andExpect(content().string(containsString("href=\"/admin/users/import\"")));
        mvc.perform(get("/admin/users/import")).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"import-form\"")));
        MvcResult result = mvc.perform(post("/admin/users/import").with(csrf())
                        .param("rows", "page.one, Page One, Technician, Bay A\r\npage.two, Page Two, Supervisor, Bay B"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"once-warning\"")))
                .andExpect(content().string(containsString("<span id=\"created-count\">2</span>")))
                .andExpect(content().string(containsString("page.one")))
                .andExpect(content().string(containsString("Page Two"))).andReturn();
        String html = result.getResponse().getContentAsString();
        assertThat(html).doesNotContain("$2a$").doesNotContain("$2b$");                    // never a hash
        assertThat(result.getResponse().getHeader("Cache-Control")).contains("no-store");  // the browser keeps no copy
        assertThat(result.getRequest().getSession().getAttributeNames().hasMoreElements()
                ? java.util.Collections.list(result.getRequest().getSession().getAttributeNames()).toString() : "")
                .doesNotContain("created");                                                // not parked in the session
        em.flush();
        assertThat(users.findByUsername("page.two").orElseThrow().getRole()).isEqualTo(Role.WORK_CENTER_SUPERVISOR);
        // The users page does not show passwords afterwards.
        String anyPassword = html.substring(html.indexOf("<code>") + 6, html.indexOf("</code>"));
        assertThat(anyPassword).hasSize(14);
        mvc.perform(get("/admin/users?q=page.")).andExpect(content().string(not(containsString(anyPassword))));
    }

    @Test
    @WithUserDetails("demo.admin")
    void aRefusedImportShowsTheProblemsAndKeepsWhatWasPasted() throws Exception {
        long before = users.count();
        mvc.perform(post("/admin/users/import").with(csrf())
                        .param("rows", "keep.this, Keep This, Technician, Bay A\nbad.line, <b>Bad</b>, Wizard, Bay A"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nothing was created.")))
                .andExpect(content().string(containsString("Line 2: Role must be")))
                .andExpect(content().string(containsString("keep.this, Keep This, Technician, Bay A")))
                .andExpect(content().string(containsString("&lt;b&gt;Bad&lt;/b&gt;")))
                .andExpect(content().string(not(containsString("<b>Bad</b>"))));
        mvc.perform(post("/admin/users/import").with(csrf())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Paste at least one line.")));
        assertThat(users.count()).isEqualTo(before);
    }

    @Test
    void importedNamesAreEscapedOnTheResultPage() throws Exception {
        mvc.perform(post("/admin/users/import").with(csrf()).with(user(logins.loadUserByUsername("demo.admin")))
                        .param("rows", "xss.user\t<script>alert(1)</script>\tTechnician\tBay A"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("&lt;script&gt;")))
                .andExpect(content().string(not(containsString("<script>alert(1)</script>"))));
    }

    @Test
    void everyoneElseIsRefusedAndATokenIsNeeded() throws Exception {
        long before = users.count();
        for (String who : new String[] {"demo.manager", "demo.supervisor", "demo.tech"}) {
            var session = user(logins.loadUserByUsername(who));
            mvc.perform(get("/admin/users/import").with(session)).andExpect(status().isForbidden());
            mvc.perform(post("/admin/users/import").with(csrf()).with(session).param("rows", "sneak.in, Sneak, Administrator"))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post("/admin/users/import").with(user(logins.loadUserByUsername("demo.admin")))
                .param("rows", "no.token, No Token, Administrator")).andExpect(status().isForbidden());
        mvc.perform(post("/admin/users/import").with(csrf()).param("rows", "anon.user, Anon, Administrator"))
                .andExpect(redirectedUrl("/login"));
        assertThat(users.count()).isEqualTo(before);
    }
}
