package com.torquebook.accounts;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

/**
 * Goes around UserAccountService and saves straight through the repository, to prove the
 * DATABASE rejects a bad account even if the application code is bypassed.
 */
@SpringBootTest
@Transactional
class AppUserDatabaseConstraintTests {

    @Autowired BusinessRepository businesses;
    @Autowired AppUserRepository users;

    Business a;
    Business b;

    @BeforeEach
    void setUp() {
        a = businesses.save(new Business("User DB Test A"));
        b = businesses.save(new Business("User DB Test B"));
    }

    private void save(Business biz, String username, String name) {
        users.saveAndFlush(new AppUser(biz, username, "hash", name, Role.TECHNICIAN));
    }

    private void expectRejected(Runnable save) {
        assertThatThrownBy(save::run).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test void nullUsernameRejected() { expectRejected(() -> save(a, null, "Name")); }
    @Test void emptyUsernameRejected() { expectRejected(() -> save(a, "", "Name")); }
    @Test void whitespaceOnlyUsernameRejected() { expectRejected(() -> save(a, "   ", "Name")); }
    @Test void untrimmedUsernameRejected() { expectRejected(() -> save(a, " db.user ", "Name")); }
    @Test void upperCaseUsernameRejected() { expectRejected(() -> save(a, "Db.User", "Name")); }
    @Test void username101CharactersRejected() { expectRejected(() -> save(a, "x".repeat(101), "Name")); }
    @Test void username100CharactersAccepted() { save(a, "x".repeat(100), "Name"); }

    @Test void duplicateUsernameRejected() {
        save(a, "db.user", "One");
        expectRejected(() -> save(a, "db.user", "Two"));
    }

    /** Usernames are unique across the whole installation, because login has no "business" box. */
    @Test void duplicateUsernameInAnotherBusinessRejected() {
        save(a, "db.user", "One");
        expectRejected(() -> save(b, "db.user", "Two"));
    }

    @Test void nullDisplayNameRejected() { expectRejected(() -> save(a, "db.user", null)); }
    @Test void emptyDisplayNameRejected() { expectRejected(() -> save(a, "db.user", "")); }
    @Test void whitespaceOnlyDisplayNameRejected() { expectRejected(() -> save(a, "db.user", "   ")); }
    @Test void untrimmedDisplayNameRejected() { expectRejected(() -> save(a, "db.user", " Name ")); }
    @Test void displayName101CharactersRejected() { expectRejected(() -> save(a, "db.user", "x".repeat(101))); }
    @Test void displayName100CharactersAccepted() { save(a, "db.user", "x".repeat(100)); }

    @Test void sameDisplayNameTwiceAccepted() {
        save(a, "db.user.one", "Same Name");
        save(a, "db.user.two", "Same Name");
    }

    @Test void nullPasswordHashRejected() {
        expectRejected(() -> users.saveAndFlush(new AppUser(a, "db.user", null, "Name", Role.TECHNICIAN)));
    }

    @Test void nullRoleRejected() {
        expectRejected(() -> users.saveAndFlush(new AppUser(a, "db.user", "hash", "Name", null)));
    }
}
