package com.torquebook.accounts;

import com.torquebook.audit.AuditLog;
import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.AuditAction;
import com.torquebook.domain.Business;
import com.torquebook.domain.Department;
import com.torquebook.domain.DepartmentRepository;
import com.torquebook.domain.Role;
import com.torquebook.domain.WorkCenter;
import com.torquebook.domain.WorkCenterRepository;
import com.torquebook.org.InvalidNameException;
import com.torquebook.org.NameRules;
import com.torquebook.security.Permission;
import com.torquebook.security.RolePermissions;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates many accounts at once from pasted text, so a large business does not have to fill
 * in the "Add a user" form a thousand times. Administrator only.
 *
 * One person per line, four fields separated by tabs (what a spreadsheet gives when you copy
 * cells) or by commas:
 *
 *     username, name, role, work center or department
 *
 * The same rules as the single form apply to every line. The import is ALL OR NOTHING: every
 * line is checked first, and if any line is wrong nothing at all is created and the page lists
 * what to fix. That is easier to reason about than "half of them went in".
 *
 * Each account gets its own random temporary password, shown once on the result page. A
 * shared starting password would let anyone in the batch log in as a colleague who has not
 * logged in yet. As with every temporary password, it must be changed at first login.
 */
@Service
public class UserImportService {

    /** A cap per paste. A bigger business imports in several goes (four for 1,000 people). */
    public static final int MAX_ROWS = 250;
    /** How many problems are listed before the rest are summed up. */
    static final int MAX_ERRORS_SHOWN = 25;

    private final AppUserRepository users;
    private final DepartmentRepository departments;
    private final WorkCenterRepository workCenters;
    private final PasswordEncoder encoder;
    private final AuditLog audit;

    public UserImportService(AppUserRepository users, DepartmentRepository departments,
                             WorkCenterRepository workCenters, PasswordEncoder encoder, AuditLog audit) {
        this.users = users;
        this.departments = departments;
        this.workCenters = workCenters;
        this.encoder = encoder;
        this.audit = audit;
    }

    /** One checked line, ready to become an account. */
    private record Row(String username, String displayName, Role role, Department department, WorkCenter workCenter) {
        String place() {
            return workCenter != null ? workCenter.getName() : department != null ? department.getName() : "-";
        }
    }

    @Transactional
    public List<ImportedUser> importUsers(AppUser caller, String text) {
        if (!RolePermissions.has(caller.getRole(), Permission.MANAGE_USERS)) {
            throw new AccessDeniedException("Role " + caller.getRole() + " may not manage user accounts.");
        }
        List<String> errors = new ArrayList<>();
        List<Row> rows = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int lineNumber = 0;
        int filled = 0;
        for (String line : (text == null ? "" : text).split("\\R")) {
            lineNumber++;
            if (line.isBlank()) continue;                    // empty lines are fine
            if (++filled > MAX_ROWS) {
                throw new UserImportException(List.of("At most " + MAX_ROWS + " people can be imported at once."
                        + " Split the list and import it in parts."));
            }
            try {
                Row row = parse(caller.getBusiness(), line);
                if (!seen.add(row.username())) {
                    throw new AccountRuleException("Username \"" + row.username() + "\" appears more than once in this list.");
                }
                if (users.existsByUsername(row.username())) {
                    throw new AccountRuleException("Username \"" + row.username() + "\" is already in use.");
                }
                rows.add(row);
            } catch (InvalidNameException | AccountRuleException e) {
                errors.add("Line " + lineNumber + ": " + e.getMessage());
            }
        }
        if (filled == 0) {
            throw new UserImportException(List.of("Paste at least one line."));
        }
        if (!errors.isEmpty()) {
            int more = errors.size() - MAX_ERRORS_SHOWN;
            List<String> shown = new ArrayList<>(errors.subList(0, Math.min(errors.size(), MAX_ERRORS_SHOWN)));
            if (more > 0) shown.add("... and " + more + " more lines with problems.");
            throw new UserImportException(shown);
        }

        // Every line is good. Make the passwords, then hash them on all processor cores at once:
        // BCrypt is slow on purpose (about a twentieth of a second each), so 250 one after
        // another would take far longer than 250 spread over the cores. parallelStream is the
        // Java counterpart of handing the items of a vector to a pool of worker threads.
        List<String> passwords = rows.stream().map(r -> passwordFor(r.username())).toList();
        List<String> hashes = passwords.parallelStream().map(encoder::encode).toList();

        List<ImportedUser> created = new ArrayList<>();
        try {
            for (int i = 0; i < rows.size(); i++) {
                Row r = rows.get(i);
                AppUser user = new AppUser(caller.getBusiness(), r.username(), hashes.get(i), r.displayName(),
                        r.role(), r.department(), r.workCenter());
                user.changePassword(hashes.get(i), true);      // temporary: must be changed at first login
                users.save(user);
                audit.record(caller, AuditAction.USER_CREATED, "User " + r.username() + " as " + r.role().name() + " (import).");
                created.add(new ImportedUser(r.username(), r.displayName(), r.role().getLabel(), r.place(), passwords.get(i)));
            }
            users.flush();
        } catch (DataIntegrityViolationException e) {
            // Somebody created one of these usernames between our check and our save. The
            // exception rolls the whole transaction back, so still nothing was created.
            throw new UserImportException(List.of("One of these usernames was taken just now. Nothing was created; try again."));
        }
        return created;
    }

    private Row parse(Business business, String line) {
        // A tab anywhere means the line came from a spreadsheet; otherwise commas separate the fields.
        String[] f = line.contains("\t") ? line.split("\t", -1) : line.split(",", -1);
        if (f.length < 3 || f.length > 4) {
            throw new AccountRuleException("Expected 4 fields (username, name, role, work center or department), found "
                    + f.length + ".");
        }
        String username = UserAccountService.cleanUsername(f[0]);
        String displayName = NameRules.normalize(f[1], "Name");
        Role role = role(f[2]);
        String place = f.length == 4 ? NameRules.normalizeOptional(f[3], "Work center or department") : null;
        switch (role) {
            case ADMINISTRATOR -> {
                if (place != null) {
                    throw new AccountRuleException("An Administrator covers the whole business. Leave the last field empty.");
                }
                return new Row(username, displayName, role, null, null);
            }
            case DEPARTMENT_MANAGER -> {
                // Looked up by name INSIDE the caller's business: another business's department is never found.
                Department d = place == null ? null
                        : departments.findByBusinessAndNameKey(business, NameRules.key(place)).orElse(null);
                if (d == null) {
                    throw new AccountRuleException("A Department Manager needs a department that exists"
                            + (place == null ? "." : "; \"" + place + "\" was not found."));
                }
                return new Row(username, displayName, role, d, null);
            }
            default -> {
                WorkCenter w = place == null ? null
                        : workCenters.findByBusinessAndNameKey(business, NameRules.key(place)).orElse(null);
                if (w == null) {
                    throw new AccountRuleException("A " + role.getLabel() + " needs a work center that exists"
                            + (place == null ? "." : "; \"" + place + "\" was not found."));
                }
                return new Row(username, displayName, role, w.getDepartment(), w);
            }
        }
    }

    /** Accepts the role as people write it: "Technician", "supervisor", "Department Manager", "admin" ... */
    static Role role(String raw) {
        String key = (raw == null ? "" : raw).toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        return switch (key) {
            case "administrator", "admin" -> Role.ADMINISTRATOR;
            case "departmentmanager", "deptmanager", "manager" -> Role.DEPARTMENT_MANAGER;
            case "workcentersupervisor", "supervisor" -> Role.WORK_CENTER_SUPERVISOR;
            case "technician", "tech" -> Role.TECHNICIAN;
            default -> throw new AccountRuleException("Role must be Administrator, Department Manager,"
                    + " Supervisor or Technician.");
        };
    }

    /** A random password that also passes the normal rules (it must not contain the username). */
    private static String passwordFor(String username) {
        while (true) {
            String candidate = TemporaryPasswords.generate();
            try {
                PasswordRules.check(candidate, username);
                return candidate;
            } catch (AccountRuleException e) {
                // Practically never happens; draw again.
            }
        }
    }
}
