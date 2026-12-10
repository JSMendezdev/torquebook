package com.torquebook.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.Role;
import com.torquebook.org.DuplicateNameException;
import com.torquebook.org.InvalidNameException;
import com.torquebook.security.LoginAttempts;
import com.torquebook.tasks.TaskTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Step 9: the account rules, called directly on the service. Uses the shared demo data
 * (admin, manager, supervisor, tech; Bay A, Bay B, Building Systems) plus a second business
 * that must never be reachable. Rolled back after each test.
 */
class UserAccountServiceTests extends TaskTestBase {

    private static final String PW = "temporary-pass-1";

    @Autowired UserAccountService accounts;
    @Autowired PasswordEncoder encoder;
    @Autowired LoginAttempts attempts;
    @Autowired UserDetailsService logins;

    private UserInput techIn(String username, String name) {
        return new UserInput(username, name, "TECHNICIAN", null, bayA.getId());
    }

    private AppUser newTech(String username) {
        return accounts.create(admin, techIn(username, "New Tech"), PW);
    }

    private Long shopFloorId() {
        return bayA.getDepartment().getId();
    }

    private void rule(Runnable action, String message) {
        assertThatThrownBy(action::run).isInstanceOf(AccountRuleException.class).hasMessage(message);
    }

    // ================= who may manage accounts =================

    @Test
    void onlyAnAdministratorMayManageAccounts() {
        Long target = tech.getId();
        for (AppUser u : new AppUser[] {manager, supervisor, tech}) {
            String who = u.getUsername();
            assertThatThrownBy(() -> accounts.list(u, "", 0)).as(who).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> accounts.require(u, target)).as(who).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> accounts.create(u, techIn("sneaky." + u.getId(), "Sneaky"), PW))
                    .as(who).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> accounts.update(u, target, techIn("x", "Changed")))
                    .as(who).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> accounts.disable(u, target)).as(who).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> accounts.enable(u, target)).as(who).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> accounts.resetPassword(u, target, PW)).as(who).isInstanceOf(AccessDeniedException.class);
        }
        assertThat(users.findByUsername("demo.tech").orElseThrow().getDisplayName()).isEqualTo("Taylor Technician");
    }

    // ================= creating =================

    @Test
    void createTrimsLowerCasesHashesAndMarksThePasswordTemporary() {
        AppUser created = accounts.create(admin, techIn("  New.Tech  ", "  Nora New  "), PW);
        assertThat(created.getUsername()).isEqualTo("new.tech");
        assertThat(created.getDisplayName()).isEqualTo("Nora New");
        assertThat(created.getBusiness().getId()).isEqualTo(demo.getId());
        assertThat(created.getRole()).isEqualTo(Role.TECHNICIAN);
        assertThat(created.getWorkCenter().getId()).isEqualTo(bayA.getId());
        assertThat(created.getDepartment().getId()).isEqualTo(shopFloorId());   // filled in from the work center
        assertThat(created.isEnabled()).isTrue();
        assertThat(created.isMustChangePassword()).isTrue();
        assertThat(created.getPasswordHash()).startsWith("$2").doesNotContain(PW);
        assertThat(encoder.matches(PW, created.getPasswordHash())).isTrue();
    }

    @Test
    void usernameEmptyWhitespaceTooLongTooShortOrOddCharactersIsRejected() {
        for (String bad : new String[] {"", "   ", " "}) {
            assertThatThrownBy(() -> newTech(bad)).isInstanceOf(InvalidNameException.class)
                    .hasMessage("Username is required.");
        }
        assertThatThrownBy(() -> newTech("x".repeat(101))).isInstanceOf(InvalidNameException.class)
                .hasMessage("Username must be 100 characters or fewer.");
        assertThatThrownBy(() -> newTech("ab")).isInstanceOf(InvalidNameException.class)
                .hasMessage("Username must be at least 3 characters.");
        for (String bad : new String[] {"two words", "-dash.first", "semi;colon", "tab\there", "<script>"}) {
            assertThatThrownBy(() -> newTech(bad)).as(bad).isInstanceOf(InvalidNameException.class)
                    .hasMessageStartingWith("Username may contain only");
        }
        assertThat(newTech("x".repeat(100)).getUsername()).hasSize(100);
    }

    @Test
    void duplicateUsernameIsRejectedIgnoringCaseAndSpaces() {
        long before = users.count();
        for (String dup : new String[] {"demo.admin", "DEMO.ADMIN", "  Demo.Tech "}) {
            assertThatThrownBy(() -> newTech(dup)).as(dup).isInstanceOf(DuplicateNameException.class)
                    .hasMessageContaining("already in use");
        }
        // Usernames are unique across the whole installation, so another business's name is taken too.
        assertThatThrownBy(() -> newTech("foreign.admin")).isInstanceOf(DuplicateNameException.class);
        assertThat(users.count()).isEqualTo(before);
    }

    @Test
    void displayNameEmptyWhitespaceOrTooLongIsRejected() {
        for (String bad : new String[] {"", "   "}) {
            assertThatThrownBy(() -> accounts.create(admin, techIn("name.test", bad), PW))
                    .isInstanceOf(InvalidNameException.class).hasMessage("Name is required.");
        }
        assertThatThrownBy(() -> accounts.create(admin, techIn("name.test", "x".repeat(101)), PW))
                .isInstanceOf(InvalidNameException.class).hasMessage("Name must be 100 characters or fewer.");
        // Display names may repeat: two people can share a name.
        accounts.create(admin, techIn("name.test", "Taylor Technician"), PW);
    }

    @Test
    void temporaryPasswordMustFollowThePasswordRules() {
        rule(() -> accounts.create(admin, techIn("pw.test", "Pw Test"), ""), "Password is required.");
        rule(() -> accounts.create(admin, techIn("pw.test", "Pw Test"), "short"), "Password must be at least 10 characters.");
        rule(() -> accounts.create(admin, techIn("pw.test", "Pw Test"), "pw.test-12345"), "Password must not contain the username.");
        assertThat(users.existsByUsername("pw.test")).isFalse();
    }

    // ================= role and placement =================

    @Test
    void theRoleMustBeOneOfTheFour() {
        for (String bad : new String[] {"", "OWNER", "administrator", null}) {
            rule(() -> accounts.create(admin, new UserInput("role.test", "Role Test", bad, null, bayA.getId()), PW),
                    "Choose a role from the list.");
        }
    }

    @Test
    void anAdministratorHasNoDepartmentOrWorkCenter() {
        AppUser a = accounts.create(admin, new UserInput("second.admin", "Second Admin", "ADMINISTRATOR", null, null), PW);
        assertThat(a.getDepartment()).isNull();
        assertThat(a.getWorkCenter()).isNull();
        rule(() -> accounts.create(admin, new UserInput("third.admin", "Third", "ADMINISTRATOR", shopFloorId(), null), PW),
                "An Administrator covers the whole business. Leave department and work center empty.");
        rule(() -> accounts.create(admin, new UserInput("third.admin", "Third", "ADMINISTRATOR", null, bayA.getId()), PW),
                "An Administrator covers the whole business. Leave department and work center empty.");
    }

    @Test
    void aDepartmentManagerHasADepartmentAndNoWorkCenter() {
        AppUser m = accounts.create(admin, new UserInput("new.manager", "New Manager", "DEPARTMENT_MANAGER", shopFloorId(), null), PW);
        assertThat(m.getDepartment().getId()).isEqualTo(shopFloorId());
        assertThat(m.getWorkCenter()).isNull();
    }

    @Test
    void aDepartmentManagerWithoutADepartmentOrWithAWorkCenterIsRejected() {
        rule(() -> accounts.create(admin, new UserInput("mgr.two", "M2", "DEPARTMENT_MANAGER", null, null), PW),
                "Choose a department from the list.");
        rule(() -> accounts.create(admin, new UserInput("mgr.two", "M2", "DEPARTMENT_MANAGER", shopFloorId(), bayA.getId()), PW),
                "A Department Manager covers a whole department. Leave the work center empty.");
        rule(() -> accounts.create(admin, new UserInput("mgr.two", "M2", "DEPARTMENT_MANAGER", 999_999_999L, null), PW),
                "Choose a department from the list.");
    }

    @Test
    void aSupervisorOrTechnicianNeedsAWorkCenterAndAMatchingDepartmentIfOneIsGiven() {
        for (String role : new String[] {"TECHNICIAN", "WORK_CENTER_SUPERVISOR"}) {
            rule(() -> accounts.create(admin, new UserInput("wc.test", "Wc", role, null, null), PW),
                    "Choose a work center from the list.");
            rule(() -> accounts.create(admin, new UserInput("wc.test", "Wc", role, shopFloorId(), null), PW),
                    "Choose a work center from the list.");
            rule(() -> accounts.create(admin, new UserInput("wc.test", "Wc", role, shopFloorId(), building.getId()), PW),
                    "That work center is not in the chosen department. Leave the department empty to use the work center's own.");
        }
        AppUser s = accounts.create(admin, new UserInput("new.sup", "New Sup", "WORK_CENTER_SUPERVISOR", shopFloorId(), bayB.getId()), PW);
        assertThat(s.getWorkCenter().getId()).isEqualTo(bayB.getId());
    }

    @Test
    void aDepartmentOrWorkCenterOfAnotherBusinessIsNeverAccepted() {
        Long foreignDept = foreignWc.getDepartment().getId();
        rule(() -> accounts.create(admin, new UserInput("x.tech", "X", "TECHNICIAN", null, foreignWc.getId()), PW),
                "Choose a work center from the list.");
        rule(() -> accounts.create(admin, new UserInput("x.mgr", "X", "DEPARTMENT_MANAGER", foreignDept, null), PW),
                "Choose a department from the list.");
        assertThat(users.existsByUsername("x.tech")).isFalse();
        assertThat(users.existsByUsername("x.mgr")).isFalse();
    }

    // ================= tenant isolation =================

    @Test
    void accountsOfAnotherBusinessAreNotFoundAndNotListed() {
        Long foreignId = foreignAdmin.getId();
        assertThatThrownBy(() -> accounts.require(admin, foreignId)).isInstanceOf(UserNotFoundException.class);
        assertThatThrownBy(() -> accounts.update(admin, foreignId, techIn("x", "Hacked"))).isInstanceOf(UserNotFoundException.class);
        assertThatThrownBy(() -> accounts.disable(admin, foreignId)).isInstanceOf(UserNotFoundException.class);
        assertThatThrownBy(() -> accounts.enable(admin, foreignId)).isInstanceOf(UserNotFoundException.class);
        assertThatThrownBy(() -> accounts.resetPassword(admin, foreignId, PW)).isInstanceOf(UserNotFoundException.class);
        assertThatThrownBy(() -> accounts.require(admin, 999_999_999L)).isInstanceOf(UserNotFoundException.class);
        assertThatThrownBy(() -> accounts.require(admin, null)).isInstanceOf(UserNotFoundException.class);
        // And the other way round: the other business's Administrator cannot reach demo accounts.
        assertThatThrownBy(() -> accounts.disable(foreignAdmin, tech.getId())).isInstanceOf(UserNotFoundException.class);
        assertThat(accounts.list(admin, "", 0).getContent()).extracting(AppUser::getUsername)
                .contains("demo.admin", "demo.tech").doesNotContain("foreign.admin");
        assertThat(accounts.list(foreignAdmin, "", 0).getContent()).extracting(AppUser::getUsername)
                .containsExactly("foreign.admin");
        AppUser stillThere = users.findByUsername("foreign.admin").orElseThrow();
        assertThat(stillThere.isEnabled()).isTrue();
        assertThat(stillThere.getDisplayName()).isEqualTo("Foreign Admin");
    }

    @Test
    void theListIsSearchedByNameOrUsernameAndTreatsPercentAsText() {
        assertThat(accounts.list(admin, "TAYLOR", 0).getContent()).extracting(AppUser::getUsername).containsExactly("demo.tech");
        assertThat(accounts.list(admin, "tech.bayb", 0).getContent()).extracting(AppUser::getUsername).containsExactly("demo.tech.bayb");
        assertThat(accounts.list(admin, "%", 0).getContent()).isEmpty();
    }

    // ================= changing =================

    @Test
    void updateChangesNameRoleAndPlacementButNeverTheUsername() {
        UserChange change = accounts.update(admin, tech.getId(),
                new UserInput("renamed.user", "  Taylor T. Technician ", "WORK_CENTER_SUPERVISOR", null, bayB.getId()));
        AppUser saved = users.findByUsername("demo.tech").orElseThrow();
        assertThat(change.user().getId()).isEqualTo(saved.getId());
        assertThat(saved.getDisplayName()).isEqualTo("Taylor T. Technician");
        assertThat(saved.getRole()).isEqualTo(Role.WORK_CENTER_SUPERVISOR);
        assertThat(saved.getWorkCenter().getId()).isEqualTo(bayB.getId());
        assertThat(users.existsByUsername("renamed.user")).isFalse();
    }

    @Test
    void updateAppliesTheNameAndPlacementRules() {
        assertThatThrownBy(() -> accounts.update(admin, tech.getId(), techIn("x", "  ")))
                .isInstanceOf(InvalidNameException.class).hasMessage("Name is required.");
        assertThatThrownBy(() -> accounts.update(admin, tech.getId(), techIn("x", "x".repeat(101))))
                .isInstanceOf(InvalidNameException.class);
        rule(() -> accounts.update(admin, tech.getId(), new UserInput("x", "T", "TECHNICIAN", null, null)),
                "Choose a work center from the list.");
        rule(() -> accounts.update(admin, tech.getId(), new UserInput("x", "T", "TECHNICIAN", null, foreignWc.getId())),
                "Choose a work center from the list.");
        assertThat(users.findByUsername("demo.tech").orElseThrow().getDisplayName()).isEqualTo("Taylor Technician");
    }

    @Test
    void anAdministratorMayRenameThemselvesButNotChangeTheirOwnRole() {
        accounts.update(admin, admin.getId(), new UserInput("x", "Alex A. Admin", "ADMINISTRATOR", null, null));
        assertThat(users.findByUsername("demo.admin").orElseThrow().getDisplayName()).isEqualTo("Alex A. Admin");
        rule(() -> accounts.update(admin, admin.getId(), new UserInput("x", "Alex", "TECHNICIAN", null, bayA.getId())),
                "You cannot change your own role. Ask another Administrator.");
        assertThat(users.findByUsername("demo.admin").orElseThrow().getRole()).isEqualTo(Role.ADMINISTRATOR);
    }

    @Test
    void movingAPersonToAnotherWorkCenterUnassignsTheirOpenTasksOnly() {
        MaintenanceTask open = scheduled(compressor, tc001, 3);
        taskService.assign(supervisor, open.getId(), tech.getId());
        UserChange change = accounts.update(admin, tech.getId(), new UserInput("x", "Taylor Technician", "TECHNICIAN", null, bayB.getId()));
        assertThat(change.unassignedTasks()).isEqualTo(1);
        MaintenanceTask after = fresh(open);
        assertThat(after.isOpen()).isTrue();
        assertThat(after.getAssignedTo()).isNull();
        assertThat(after.getAssignedBy()).isNull();
        assertThat(after.getAssignedAt()).isNull();
    }

    @Test
    void changingOnlyTheNameKeepsAssignedTasks() {
        MaintenanceTask open = scheduled(compressor, tc001, 3);
        taskService.assign(supervisor, open.getId(), tech.getId());
        UserChange change = accounts.update(admin, tech.getId(), techIn("x", "Taylor Renamed"));
        assertThat(change.unassignedTasks()).isZero();
        assertThat(fresh(open).getAssignedTo().getId()).isEqualTo(tech.getId());
    }

    // ================= disabling and enabling =================

    @Test
    void disablingStopsLoginUnassignsOpenTasksAndDeletesNothing() {
        MaintenanceTask open = scheduled(compressor, tc001, 3);
        taskService.assign(supervisor, open.getId(), tech.getId());
        long before = users.count();
        UserChange change = accounts.disable(admin, tech.getId());
        assertThat(change.unassignedTasks()).isEqualTo(1);
        assertThat(change.user().isEnabled()).isFalse();
        assertThat(users.count()).isEqualTo(before);
        assertThat(fresh(open).getAssignedTo()).isNull();
        assertThat(logins.loadUserByUsername("demo.tech").isEnabled()).isFalse();
        // A disabled person is no longer offered for assignment, and cannot be given a task.
        MaintenanceTask again = fresh(open);
        assertThat(taskService.assigneeOptionsFor(supervisor, again)).extracting(o -> o.id()).doesNotContain(tech.getId());
        assertThatThrownBy(() -> taskService.assign(supervisor, again.getId(), tech.getId()))
                .isInstanceOf(com.torquebook.tasks.TaskRuleException.class);

        assertThat(accounts.enable(admin, tech.getId()).isEnabled()).isTrue();
        assertThat(logins.loadUserByUsername("demo.tech").isEnabled()).isTrue();
    }

    @Test
    void anAdministratorCannotDisableTheirOwnAccount() {
        rule(() -> accounts.disable(admin, admin.getId()), "You cannot disable your own account. Ask another Administrator.");
        assertThat(users.findByUsername("demo.admin").orElseThrow().isEnabled()).isTrue();
    }

    // ================= passwords =================

    @Test
    void resetPasswordSetsATemporaryPasswordAndClearsALoginLock() {
        for (int i = 0; i < LoginAttempts.MAX_FAILURES; i++) attempts.recordFailure("demo.tech");
        assertThat(attempts.isLocked("demo.tech")).isTrue();
        try {
            AppUser saved = accounts.resetPassword(admin, tech.getId(), "brand-new-temp-1");
            assertThat(saved.isMustChangePassword()).isTrue();
            assertThat(encoder.matches("brand-new-temp-1", saved.getPasswordHash())).isTrue();
            assertThat(encoder.matches("demo-only-tech-pw", saved.getPasswordHash())).isFalse();
            assertThat(attempts.isLocked("demo.tech")).isFalse();
        } finally {
            attempts.recordSuccess("demo.tech");
        }
    }

    @Test
    void resetPasswordFollowsTheRulesAndIsNotForYourOwnAccount() {
        rule(() -> accounts.resetPassword(admin, tech.getId(), "short"), "Password must be at least 10 characters.");
        rule(() -> accounts.resetPassword(admin, tech.getId(), "x-demo.tech-x"), "Password must not contain the username.");
        rule(() -> accounts.resetPassword(admin, admin.getId(), "brand-new-temp-1"), "Use \"Change password\" for your own account.");
        assertThat(encoder.matches("demo-only-tech-pw", users.findByUsername("demo.tech").orElseThrow().getPasswordHash())).isTrue();
    }

    @Test
    void changingYourOwnPasswordNeedsTheCurrentOneAndTwoMatchingNewOnes() {
        String current = "demo-only-tech-pw";
        rule(() -> accounts.changeOwnPassword(tech, "wrong", "my-own-secret-9", "my-own-secret-9"), "Current password is not correct.");
        rule(() -> accounts.changeOwnPassword(tech, null, "my-own-secret-9", "my-own-secret-9"), "Current password is not correct.");
        rule(() -> accounts.changeOwnPassword(tech, current, "short", "short"), "Password must be at least 10 characters.");
        rule(() -> accounts.changeOwnPassword(tech, current, "my-own-secret-9", "my-own-secret-8"), "The two new passwords do not match.");
        rule(() -> accounts.changeOwnPassword(tech, current, current, current), "The new password must be different from the current one.");
        assertThat(encoder.matches(current, users.findByUsername("demo.tech").orElseThrow().getPasswordHash())).isTrue();

        accounts.changeOwnPassword(tech, current, "my-own-secret-9", "my-own-secret-9");
        AppUser saved = users.findByUsername("demo.tech").orElseThrow();
        assertThat(encoder.matches("my-own-secret-9", saved.getPasswordHash())).isTrue();
        assertThat(saved.isMustChangePassword()).isFalse();
    }

    @Test
    void choosingYourOwnPasswordEndsTheTemporaryState() {
        AppUser created = newTech("fresh.tech");
        assertThat(created.isMustChangePassword()).isTrue();
        accounts.changeOwnPassword(created, PW, "my-own-secret-9", "my-own-secret-9");
        assertThat(users.findByUsername("fresh.tech").orElseThrow().isMustChangePassword()).isFalse();
    }
}
