package com.torquebook.accounts;

import com.torquebook.domain.AuditAction;
import com.torquebook.audit.AuditLog;
import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Business;
import com.torquebook.domain.Department;
import com.torquebook.domain.DepartmentRepository;
import com.torquebook.domain.MaintenanceTaskRepository;
import com.torquebook.domain.Role;
import com.torquebook.domain.WorkCenter;
import com.torquebook.domain.WorkCenterRepository;
import com.torquebook.org.ConstraintErrors;
import com.torquebook.org.DuplicateNameException;
import com.torquebook.org.InvalidNameException;
import com.torquebook.org.NameRules;
import com.torquebook.org.Paging;
import com.torquebook.org.SearchText;
import com.torquebook.security.LoginAttempts;
import com.torquebook.security.Permission;
import com.torquebook.security.RolePermissions;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Step 9: user accounts. Creating, changing, disabling and enabling accounts and resetting
 * passwords need MANAGE_USERS (the Administrator), checked here from the caller's STORED role,
 * and only ever touch accounts of the caller's own business (another business's id is a 404).
 * Changing your own password needs no permission, only your current password.
 *
 * Where a person works follows from their role:
 *   - Administrator: the whole business, so no department and no work center;
 *   - Department Manager: one department, no work center;
 *   - Supervisor and Technician: one work center (its department is filled in from it).
 *
 * Safety rules:
 *   - An Administrator cannot disable their own account or change their own role, so there is
 *     always at least one working Administrator (the one doing the change).
 *   - Accounts are never deleted: history records point to the people who did the work.
 *   - When a person is disabled, or their role or work center changes, their OPEN tasks are
 *     unassigned in the same transaction, so no task stays with someone who cannot do it.
 *   - A password chosen by an Administrator is temporary: the person must replace it at their
 *     next login. Only BCrypt hashes are stored.
 */
@Service
public class UserAccountService {

    public static final int MIN_USERNAME = 3;

    private static final Pattern USERNAME = Pattern.compile("[a-z0-9][a-z0-9._-]*");
    private static final Sort BY_USERNAME = Sort.by("username");

    private final AppUserRepository users;
    private final DepartmentRepository departments;
    private final WorkCenterRepository workCenters;
    private final MaintenanceTaskRepository tasks;
    private final PasswordEncoder encoder;
    private final LoginAttempts attempts;
    private final AuditLog audit;

    public UserAccountService(AppUserRepository users, DepartmentRepository departments,
                              WorkCenterRepository workCenters, MaintenanceTaskRepository tasks,
                              PasswordEncoder encoder, LoginAttempts attempts, AuditLog audit) {
        this.audit = audit;
        this.users = users;
        this.departments = departments;
        this.workCenters = workCenters;
        this.tasks = tasks;
        this.encoder = encoder;
        this.attempts = attempts;
    }

    // ---------------- reading ----------------

    /** One page of the accounts of the caller's business, by username. */
    @Transactional(readOnly = true)
    public Page<AppUser> list(AppUser caller, String search, int page) {
        requireManage(caller);
        return users.searchInBusiness(caller.getBusiness(), SearchText.containsPattern(search),
                Paging.page(page, BY_USERNAME));
    }

    /** One account of the caller's business; unknown ids and other businesses are both 404. */
    @Transactional(readOnly = true)
    public AppUser require(AppUser caller, Long id) {
        requireManage(caller);
        if (id == null) throw new UserNotFoundException();
        return users.findByIdAndBusiness(id, caller.getBusiness()).orElseThrow(UserNotFoundException::new);
    }

    // ---------------- creating and changing ----------------

    /** Creates an account with a temporary password that the person must change at first login. */
    @Transactional
    public AppUser create(AppUser caller, UserInput in, String temporaryPassword) {
        requireManage(caller);
        String username = cleanUsername(in.username());
        String displayName = NameRules.normalize(in.displayName(), "Name");
        Role role = parseRole(in.role());
        Placement where = placementFor(caller.getBusiness(), role, in.departmentId(), in.workCenterId());
        PasswordRules.check(temporaryPassword, username);
        if (users.existsByUsername(username)) {
            throw duplicate(username);
        }
        AppUser created = new AppUser(caller.getBusiness(), username, encoder.encode(temporaryPassword),
                displayName, role, where.department(), where.workCenter());
        created.changePassword(created.getPasswordHash(), true);
        AppUser saved;
        try {
            saved = users.saveAndFlush(created);
        } catch (DataIntegrityViolationException e) {
            // Two requests racing past the check above: the unique constraint is the final guard.
            if (ConstraintErrors.violates(e, AppUser.UK_USERNAME)) throw duplicate(username);
            throw e;
        }
        audit.record(caller, AuditAction.USER_CREATED, "User " + username + " as " + role.name() + ".");
        return saved;
    }

    /**
     * Changes the name, role and placement. The username never changes (history and logs refer
     * to it). If the role or the work center changes, the person's open tasks are unassigned.
     */
    @Transactional
    public UserChange update(AppUser caller, Long id, UserInput in) {
        AppUser target = require(caller, id);
        String displayName = NameRules.normalize(in.displayName(), "Name");
        Role role = parseRole(in.role());
        if (isSelf(caller, target) && role != target.getRole()) {
            throw new AccountRuleException("You cannot change your own role. Ask another Administrator.");
        }
        Placement where = placementFor(caller.getBusiness(), role, in.departmentId(), in.workCenterId());
        boolean moved = role != target.getRole() || !Objects.equals(idOf(target.getWorkCenter()), idOf(where.workCenter()));
        target.changeProfile(displayName, role, where.department(), where.workCenter());
        users.saveAndFlush(target);
        int unassigned = moved ? tasks.unassignOpenFor(target) : 0;
        audit.record(caller, AuditAction.USER_CHANGED, "User " + target.getUsername() + ": role " + role.name()
                + ", work center " + (where.workCenter() == null ? "none" : "\"" + where.workCenter().getName() + "\"")
                + "; open tasks unassigned: " + unassigned + ".");
        return new UserChange(require(caller, id), unassigned);
    }

    /** Stops the account from logging in and takes its open tasks away. Nothing is deleted. */
    @Transactional
    public UserChange disable(AppUser caller, Long id) {
        AppUser target = require(caller, id);
        if (isSelf(caller, target)) {
            throw new AccountRuleException("You cannot disable your own account. Ask another Administrator.");
        }
        target.setEnabled(false);
        users.saveAndFlush(target);
        int unassigned = tasks.unassignOpenFor(target);
        audit.record(caller, AuditAction.USER_DISABLED, "User " + target.getUsername()
                + "; open tasks unassigned: " + unassigned + ".");
        return new UserChange(require(caller, id), unassigned);
    }

    @Transactional
    public AppUser enable(AppUser caller, Long id) {
        AppUser target = require(caller, id);
        target.setEnabled(true);
        audit.record(caller, AuditAction.USER_ENABLED, "User " + target.getUsername() + ".");
        return users.saveAndFlush(target);
    }

    // ---------------- passwords ----------------

    /**
     * An Administrator gives someone else a new temporary password (the "forgot my password"
     * path: there is no e-mail in this app). The person must change it at next login, and any
     * login lock on the username is cleared.
     */
    @Transactional
    public AppUser resetPassword(AppUser caller, Long id, String temporaryPassword) {
        AppUser target = require(caller, id);
        if (isSelf(caller, target)) {
            throw new AccountRuleException("Use \"Change password\" for your own account.");
        }
        PasswordRules.check(temporaryPassword, target.getUsername());
        target.changePassword(encoder.encode(temporaryPassword), true);
        AppUser saved = users.saveAndFlush(target);
        attempts.recordSuccess(target.getUsername());
        audit.record(caller, AuditAction.PASSWORD_RESET, "Temporary password set for user " + target.getUsername() + ".");
        return saved;
    }

    /** Anyone changes their own password by proving they know the current one. */
    @Transactional
    public void changeOwnPassword(AppUser user, String current, String replacement, String repeated) {
        // Security review 2, S4: wrong "current password" guesses count like wrong logins, so a
        // person at an unattended, logged-in computer cannot try passwords without limit.
        if (attempts.isLocked(user.getUsername())) {
            throw new AccountRuleException("Too many wrong attempts. Wait 15 minutes and try again.");
        }
        if (current == null || !encoder.matches(current, user.getPasswordHash())) {
            attempts.recordFailure(user.getUsername());
            throw new AccountRuleException("Current password is not correct.");
        }
        attempts.recordSuccess(user.getUsername());
        PasswordRules.check(replacement, user.getUsername());
        if (!replacement.equals(repeated)) {
            throw new AccountRuleException("The two new passwords do not match.");
        }
        if (encoder.matches(replacement, user.getPasswordHash())) {
            throw new AccountRuleException("The new password must be different from the current one.");
        }
        user.changePassword(encoder.encode(replacement), false);
        users.saveAndFlush(user);
        audit.record(user, AuditAction.PASSWORD_CHANGED, "Changed their own password.");
    }

    // ---------------- rules ----------------

    /** Trimmed, lower-cased, 3 to 100 characters: letters, digits, dot, dash, underscore. */
    public static String cleanUsername(String raw) {
        String username = NameRules.normalize(raw, "Username").toLowerCase(Locale.ROOT);
        if (username.length() < MIN_USERNAME) {
            throw new InvalidNameException("Username must be at least " + MIN_USERNAME + " characters.");
        }
        if (!USERNAME.matcher(username).matches()) {
            throw new InvalidNameException("Username may contain only letters, digits, dots, dashes and"
                    + " underscores, and must start with a letter or digit.");
        }
        return username;
    }

    private static Role parseRole(String raw) {
        try {
            return Role.valueOf(raw == null ? "" : raw.strip());
        } catch (IllegalArgumentException e) {
            throw new AccountRuleException("Choose a role from the list.");
        }
    }

    private record Placement(Department department, WorkCenter workCenter) {}

    /** The ids came from the browser, so both are looked up WITHIN the caller's business. */
    private Placement placementFor(Business business, Role role, Long departmentId, Long workCenterId) {
        switch (role) {
            case ADMINISTRATOR -> {
                if (departmentId != null || workCenterId != null) {
                    throw new AccountRuleException("An Administrator covers the whole business."
                            + " Leave department and work center empty.");
                }
                return new Placement(null, null);
            }
            case DEPARTMENT_MANAGER -> {
                if (workCenterId != null) {
                    throw new AccountRuleException("A Department Manager covers a whole department."
                            + " Leave the work center empty.");
                }
                Department d = departmentId == null ? null
                        : departments.findByIdAndBusiness(departmentId, business).orElse(null);
                if (d == null) {
                    throw new AccountRuleException("Choose a department from the list.");
                }
                return new Placement(d, null);
            }
            default -> {
                WorkCenter w = workCenterId == null ? null
                        : workCenters.findByIdAndBusiness(workCenterId, business).orElse(null);
                if (w == null) {
                    throw new AccountRuleException("Choose a work center from the list.");
                }
                if (departmentId != null && !w.getDepartment().getId().equals(departmentId)) {
                    throw new AccountRuleException("That work center is not in the chosen department."
                            + " Leave the department empty to use the work center's own.");
                }
                return new Placement(w.getDepartment(), w);
            }
        }
    }

    private static void requireManage(AppUser caller) {
        if (!RolePermissions.has(caller.getRole(), Permission.MANAGE_USERS)) {
            throw new AccessDeniedException("Role " + caller.getRole() + " may not manage user accounts.");
        }
    }

    private static boolean isSelf(AppUser caller, AppUser target) {
        return caller.getId().equals(target.getId());
    }

    private static Long idOf(WorkCenter w) {
        return w == null ? null : w.getId();
    }

    private static DuplicateNameException duplicate(String username) {
        return new DuplicateNameException("Username \"" + username + "\" is already in use.");
    }
}
