package com.torquebook.audit;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.AuditAction;
import com.torquebook.domain.AuditEvent;
import com.torquebook.domain.AuditEventRepository;
import com.torquebook.org.Paging;
import com.torquebook.org.SearchText;
import com.torquebook.security.Permission;
import com.torquebook.security.RolePermissions;
import java.time.Clock;
import java.util.Locale;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Step 14: the audit log. The services call record(...) right after a change succeeds.
 *
 * record() is Transactional with the default setting, which means "join the transaction that
 * is already running". So the log line and the change it describes are saved together or not
 * at all: there is never a line for a change that was rolled back, and never a change without
 * its line.
 *
 * Logins, failed logins and permission denials happen outside any transaction and are saved
 * on their own. A failed login is logged only when the username belongs to an account (a
 * made-up name belongs to no business, and logging it would let anyone fill the database);
 * the login lock limits those to a handful per username per quarter of an hour.
 *
 * Reading: only a role with VIEW_AUDIT_LOG (the Administrator), and only their own business.
 */
@Service
public class AuditLog {

    private final AuditEventRepository events;
    private final AppUserRepository users;
    private final Clock clock;

    public AuditLog(AuditEventRepository events, AppUserRepository users, Clock clock) {
        this.events = events;
        this.users = users;
        this.clock = clock;
    }

    /** One line: this account did this. The detail is cut to fit and line breaks are removed. */
    @Transactional
    public void record(AppUser actor, AuditAction action, String detail) {
        events.save(new AuditEvent(actor.getBusiness(), clock.instant(), actor.getUsername(), action, clean(detail)));
    }

    @Transactional
    public void loginSucceeded(String username) {
        account(username).ifPresent(u -> record(u, AuditAction.LOGIN, "Logged in."));
    }

    /** A wrong password for a username that exists. Unknown usernames are not logged (see above). */
    @Transactional
    public void loginFailed(String typedUsername) {
        account(typedUsername).ifPresent(u -> record(u, AuditAction.LOGIN_FAILED, "Wrong password."));
    }

    /** A logged-in user asked for something their role does not allow (HTTP 403). */
    @Transactional
    public void accessDenied(String username, String what) {
        account(username).ifPresent(u -> record(u, AuditAction.ACCESS_DENIED, what));
    }

    /** One page of the caller's business, newest first. */
    @Transactional(readOnly = true)
    public Page<AuditEvent> list(AppUser caller, String search, AuditAction action, int page) {
        if (!RolePermissions.has(caller.getRole(), Permission.VIEW_AUDIT_LOG)) {
            throw new AccessDeniedException("Role " + caller.getRole() + " may not view the audit log.");
        }
        return events.search(caller.getBusiness(), action, SearchText.containsPattern(search),
                Paging.page(page, Sort.by(Sort.Direction.DESC, "occurredAt", "id")));
    }

    private Optional<AppUser> account(String username) {
        String key = username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
        return key.isEmpty() || key.length() > 100 ? Optional.empty() : users.findByUsername(key);
    }

    static String clean(String detail) {
        String d = (detail == null ? "" : detail).replaceAll("\\p{Cntrl}", " ").strip();
        if (d.isEmpty()) d = "-";
        return d.length() > AuditEvent.DETAIL_LENGTH ? d.substring(0, AuditEvent.DETAIL_LENGTH) : d;
    }
}
