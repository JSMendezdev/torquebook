package com.torquebook.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

import com.torquebook.accounts.AccountRuleException;
import com.torquebook.accounts.UserAccountService;
import com.torquebook.accounts.UserInput;
import com.torquebook.domain.AppUser;
import com.torquebook.domain.AuditAction;
import com.torquebook.domain.AuditEvent;
import com.torquebook.domain.AuditEventRepository;
import com.torquebook.domain.Frequency;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.Role;
import com.torquebook.domain.TaskCard;
import com.torquebook.equipment.EquipmentInput;
import com.torquebook.tasks.CompletionService;
import com.torquebook.tasks.TaskCardInput;
import com.torquebook.tasks.TaskTestBase;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithUserDetails;

/**
 * Step 14: the audit log. Rolled back after each test. Other test classes may have left lines
 * behind, so every check here looks at the lines written since the test began.
 */
class AuditLogTests extends TaskTestBase {

    private static final String PW = "audit-test-pw-1";

    @Autowired AuditLog audit;
    @Autowired AuditEventRepository events;
    @Autowired UserAccountService accounts;
    @Autowired CompletionService completion;
    @Autowired UserDetailsService logins;
    @Autowired PasswordEncoder encoder;

    /** Every line written after this id belongs to the running test. */
    private long mark() {
        em.flush();
        Long max = em.createQuery("select max(a.id) from AuditEvent a", Long.class).getSingleResult();
        return max == null ? 0 : max;
    }

    private List<AuditEvent> since(long mark) {
        em.flush();
        return em.createQuery("select a from AuditEvent a where a.id > :m order by a.id", AuditEvent.class)
                .setParameter("m", mark).getResultList();
    }

    private AuditEvent only(long mark) {
        List<AuditEvent> lines = since(mark);
        assertThat(lines).hasSize(1);
        return lines.get(0);
    }

    private void expect(long mark, String who, AuditAction action, String... detailParts) {
        AuditEvent line = only(mark);
        assertThat(line.getActorUsername()).isEqualTo(who);
        assertThat(line.getAction()).isEqualTo(action);
        if (detailParts.length > 0) {
            assertThat(line.getDetail()).contains(detailParts);
        }
        assertThat(line.getOccurredAt()).isNotNull();
    }

    // ================= every change writes one line =================

    @Test
    void organizationChangesAreLogged() {
        long m = mark();
        org.createDepartment(admin, "Audit Dept");
        expect(m, "demo.admin", AuditAction.DEPARTMENT_CREATED, "Audit Dept");
        m = mark();
        org.createWorkCenter(admin, bayA.getDepartment().getId(), "Audit WC");
        expect(m, "demo.admin", AuditAction.WORK_CENTER_CREATED, "Audit WC", bayA.getDepartment().getName());
    }

    @Test
    void equipmentChangesAreLogged() {
        long m = mark();
        var made = service.register(manager, bayA.getId(), new EquipmentInput("Audit Press", "AUD-1", null, null, null));
        expect(m, "demo.manager", AuditAction.EQUIPMENT_REGISTERED, "AUD-1", "Audit Press", bayA.getName());
        m = mark();
        service.update(manager, made.getId(), bayB.getId(), new EquipmentInput("Audit Press 2", "AUD-1", null, null, null),
                "OUT_OF_SERVICE");
        expect(m, "demo.manager", AuditAction.EQUIPMENT_EDITED, "AUD-1", "Audit Press 2", "OUT_OF_SERVICE", bayB.getName());
        scheduled(made, tc001, 2);
        m = mark();
        service.retire(admin, made.getId());
        expect(m, "demo.admin", AuditAction.EQUIPMENT_RETIRED, "AUD-1", "open tasks cancelled: 1");
    }

    @Test
    void taskChangesAreLogged() {
        long m = mark();
        MaintenanceTask t = scheduled(compressor, tc001, 3);
        String what = "Task " + t.getId() + ": TC-001 on " + compressor.getEquipmentCode();
        expect(m, "demo.admin", AuditAction.TASK_SCHEDULED, what, "due " + today.plusDays(3));   // scheduled() acts as the Administrator
        m = mark();
        taskService.assign(supervisor, t.getId(), tech.getId());
        expect(m, "demo.supervisor", AuditAction.TASK_ASSIGNED, what, "to demo.tech");
        m = mark();
        taskService.unassign(supervisor, t.getId());
        expect(m, "demo.supervisor", AuditAction.TASK_UNASSIGNED, what);
        taskService.assign(supervisor, t.getId(), tech.getId());
        m = mark();
        completion.complete(tech, t.getId(), "Notes are NOT copied into the log.");
        expect(m, "demo.tech", AuditAction.TASK_COMPLETED, what, "next task due " + today.plusMonths(1));
        assertThat(only(m).getDetail()).doesNotContain("Notes are");
        MaintenanceTask other = scheduled(pump, tc002, 5);
        m = mark();
        taskService.cancel(admin, other.getId());
        expect(m, "demo.admin", AuditAction.TASK_CANCELLED, "Task " + other.getId());
    }

    @Test
    void taskCardChangesAreLogged() {
        TaskCardInput in = new TaskCardInput("AUD-CARD", "Audit Card", null, Frequency.WEEKLY, 10, null, null, null,
                List.of("Step."));
        long m = mark();
        TaskCard card = cardService.create(admin, in);
        expect(m, "demo.admin", AuditAction.TASK_CARD_CREATED, "AUD-CARD", "Audit Card");
        m = mark();
        cardService.revise(admin, card.getId(), new TaskCardInput("x", "Audit Card v2", null, Frequency.WEEKLY, 10, null,
                null, null, List.of("Step.")));
        expect(m, "demo.admin", AuditAction.TASK_CARD_REVISED, "AUD-CARD", "revision 2");
        m = mark();
        cardService.retire(admin, card.getId());
        expect(m, "demo.admin", AuditAction.TASK_CARD_RETIRED, "AUD-CARD");
        m = mark();
        cardService.reactivate(admin, card.getId());
        expect(m, "demo.admin", AuditAction.TASK_CARD_REACTIVATED, "AUD-CARD");
    }

    @Test
    void accountChangesAreLoggedAndNeverContainAPassword() {
        long start = mark();
        long m = start;
        AppUser made = accounts.create(admin, new UserInput("audit.person", "Audit Person", "TECHNICIAN", null, bayA.getId()), PW);
        expect(m, "demo.admin", AuditAction.USER_CREATED, "audit.person", "TECHNICIAN");
        m = mark();
        accounts.update(admin, made.getId(), new UserInput("x", "Audit Person", "WORK_CENTER_SUPERVISOR", null, bayB.getId()));
        expect(m, "demo.admin", AuditAction.USER_CHANGED, "audit.person", "WORK_CENTER_SUPERVISOR", bayB.getName());
        m = mark();
        accounts.resetPassword(admin, made.getId(), "second-" + PW);
        expect(m, "demo.admin", AuditAction.PASSWORD_RESET, "audit.person");
        m = mark();
        accounts.changeOwnPassword(users.findByUsername("audit.person").orElseThrow(), "second-" + PW, "third-" + PW, "third-" + PW);
        expect(m, "audit.person", AuditAction.PASSWORD_CHANGED);
        m = mark();
        accounts.disable(admin, made.getId());
        expect(m, "demo.admin", AuditAction.USER_DISABLED, "audit.person");
        m = mark();
        accounts.enable(admin, made.getId());
        expect(m, "demo.admin", AuditAction.USER_ENABLED, "audit.person");
        assertThat(since(start)).hasSize(6).allSatisfy(line -> assertThat(line.getDetail()).doesNotContain(PW));
    }

    @Test
    void aRefusedChangeWritesNoLine() {
        long m = mark();
        assertThatThrownBy(() -> org.createDepartment(tech, "Nope")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> org.createDepartment(admin, "   ")).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> accounts.disable(admin, admin.getId())).isInstanceOf(AccountRuleException.class);
        assertThatThrownBy(() -> cardService.retire(admin, foreignCard.getId())).isInstanceOf(RuntimeException.class);
        assertThat(since(m)).isEmpty();
    }

    @Test
    void aLongOrMultiLineDetailIsMadeSafe() {
        assertThat(AuditLog.clean("a\r\nb\tc")).isEqualTo("a  b c");
        assertThat(AuditLog.clean("x".repeat(900))).hasSize(AuditEvent.DETAIL_LENGTH);
        assertThat(AuditLog.clean(null)).isEqualTo("-");
        assertThat(AuditLog.clean("   ")).isEqualTo("-");
        long m = mark();
        audit.record(admin, AuditAction.LOGIN, "y".repeat(900));
        assertThat(only(m).getDetail()).hasSize(500);
    }

    // ================= logins and refusals =================

    @Test
    void loginsAndFailedLoginsAreLoggedForRealAccountsOnly() throws Exception {
        users.saveAndFlush(new AppUser(demo, "audit.login", encoder.encode(PW), "Audit Login", Role.TECHNICIAN, bayA.getDepartment(), bayA));
        long m = mark();
        mvc.perform(formLogin().user("audit.login").password("wrong-password"));
        expect(m, "audit.login", AuditAction.LOGIN_FAILED, "Wrong password");
        assertThat(only(m).getDetail()).doesNotContain("wrong-password");
        m = mark();
        mvc.perform(formLogin().user("  Audit.Login ").password(PW)).andExpect(redirectedUrl("/dashboard"));
        expect(m, "audit.login", AuditAction.LOGIN);
        m = mark();
        mvc.perform(formLogin().user("nobody.by.this.name").password("whatever-1234"));
        mvc.perform(formLogin().user("x".repeat(500)).password("whatever-1234"));
        mvc.perform(formLogin().user("").password(""));
        assertThat(since(m)).isEmpty();
    }

    @Test
    void aRefusedRequestIsLoggedWithoutItsQueryString() throws Exception {
        long m = mark();
        mvc.perform(get("/admin/users?q=secret-search").with(user(logins.loadUserByUsername("demo.tech"))))
                .andExpect(status().isForbidden());
        expect(m, "demo.tech", AuditAction.ACCESS_DENIED, "GET /admin/users");
        assertThat(only(m).getDetail()).doesNotContain("secret-search");
        m = mark();
        mvc.perform(post("/task-cards/" + tc001.getId() + "/retire").with(csrf()).with(user(logins.loadUserByUsername("demo.manager"))))
                .andExpect(status().isForbidden());
        expect(m, "demo.manager", AuditAction.ACCESS_DENIED, "POST /task-cards/" + tc001.getId() + "/retire");
    }

    @Test
    void aMissingFormTokenOrNoLoginIsNotLoggedAsARefusal() throws Exception {
        long m = mark();
        mvc.perform(post("/task-cards/" + tc001.getId() + "/retire").with(user(logins.loadUserByUsername("demo.admin"))))
                .andExpect(status().isForbidden());                              // no CSRF token
        mvc.perform(get("/admin/audit")).andExpect(redirectedUrl("/login"));      // nobody logged in
        mvc.perform(get("/tasks/999999999").with(user(logins.loadUserByUsername("demo.tech"))))
                .andExpect(status().isNotFound());                               // 404 is not a refusal
        assertThat(since(m)).isEmpty();
    }

    // ================= reading =================

    @Test
    void onlyTheAdministratorMayReadTheLog() throws Exception {
        for (AppUser u : new AppUser[] {manager, supervisor, tech}) {
            assertThatThrownBy(() -> audit.list(u, "", null, 0)).as(u.getUsername()).isInstanceOf(AccessDeniedException.class);
            mvc.perform(get("/admin/audit").with(user(logins.loadUserByUsername(u.getUsername()))))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/dashboard").with(user(logins.loadUserByUsername(u.getUsername()))))
                    .andExpect(content().string(not(containsString("/admin/audit"))));
        }
        mvc.perform(get("/dashboard").with(user(logins.loadUserByUsername("demo.admin"))))
                .andExpect(content().string(containsString("href=\"/admin/audit\"")));
    }

    @Test
    @WithUserDetails("demo.admin")
    void thePageListsNewestFirstAndFiltersByTextAndKind() throws Exception {
        org.createDepartment(admin, "Zebra Audit Dept");
        cardService.retire(admin, tc004.getId());
        em.flush();
        List<AuditEvent> newest = audit.list(admin, "", null, 0).getContent();
        assertThat(newest.get(0).getAction()).isEqualTo(AuditAction.TASK_CARD_RETIRED);
        assertThat(newest.get(1).getAction()).isEqualTo(AuditAction.DEPARTMENT_CREATED);
        assertThat(audit.list(admin, "", null, 0).getSize()).isEqualTo(25);

        mvc.perform(get("/admin/audit")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Zebra Audit Dept")))
                .andExpect(content().string(containsString("Task card retired")));
        mvc.perform(get("/admin/audit").param("q", "zebra audit")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Zebra Audit Dept")))
                .andExpect(content().string(not(containsString("<td>Task card retired</td>"))));
        mvc.perform(get("/admin/audit").param("action", "TASK_CARD_RETIRED").param("q", "TC-004")).andExpect(status().isOk())
                .andExpect(content().string(containsString("<td>Task card retired</td>")))
                .andExpect(content().string(not(containsString("Zebra Audit Dept"))));
        mvc.perform(get("/admin/audit").param("q", "no-such-text-anywhere-%_")).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"no-events\"")));
        // Nonsense filter values and page numbers are harmless.
        mvc.perform(get("/admin/audit").param("action", "DROP TABLE").param("page", "-5")).andExpect(status().isOk());
        mvc.perform(get("/admin/audit").param("page", "999999")).andExpect(status().isOk());
        assertThat(audit.list(admin, "%", null, 0).getContent()).isEmpty();      // % is text, not a wildcard
    }

    @Test
    @WithUserDetails("demo.admin")
    void anotherBusinessesLinesAreNeverShown() throws Exception {
        cardService.retire(foreignAdmin, foreignCard.getId());
        audit.record(foreignAdmin, AuditAction.DEPARTMENT_CREATED, "Foreign Secret Dept");
        em.flush();
        assertThat(audit.list(admin, "foreign", null, 0).getContent()).isEmpty();
        // The other business sees its own lines (the test data's card, the retirement, the line above) and only those.
        assertThat(audit.list(foreignAdmin, "", null, 0).getContent()).isNotEmpty()
                .allMatch(line -> line.getActorUsername().equals("foreign.admin"))
                .anyMatch(line -> line.getDetail().equals("Foreign Secret Dept"));
        assertThat(audit.list(foreignAdmin, "demo.", null, 0).getContent()).isEmpty();
        mvc.perform(get("/admin/audit")).andExpect(content().string(not(containsString("Foreign Secret Dept"))))
                .andExpect(content().string(not(containsString("foreign.admin"))));
    }

    @Test
    @WithUserDetails("demo.admin")
    void logTextIsEscapedOnThePage() throws Exception {
        org.createDepartment(admin, "<script>alert(9)</script>");
        em.flush();
        mvc.perform(get("/admin/audit")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("<script>alert(9)</script>"))))
                .andExpect(content().string(containsString("&lt;script&gt;")));
    }

    @Test
    void theLogHasNoWayToChangeOrDeleteALine() {
        assertThat(AuditEventRepository.class.getMethods()).extracting(java.lang.reflect.Method::getName)
                .containsExactlyInAnyOrder("save", "count", "search");
        assertThat(AuditEvent.class.getMethods()).extracting(java.lang.reflect.Method::getName)
                .noneMatch(name -> name.startsWith("set"));
    }
}
