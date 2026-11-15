package com.torquebook.tasks;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Business;
import com.torquebook.domain.MaintenanceRecord;
import com.torquebook.domain.MaintenanceRecordRepository;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.MaintenanceTaskRepository;
import com.torquebook.security.Permission;
import com.torquebook.security.RolePermissions;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Step 7: what the dashboard shows. Four short lists, each limited to the user's scope in the
 * database query and capped at ROWS rows (the total is counted by the database too):
 *   - overdue:  OPEN tasks whose due date is before today;
 *   - upcoming: OPEN tasks due today or later;
 *   - mine:     OPEN tasks assigned to the logged-in user;
 *   - recent:   the newest completion records.
 *
 * Scope, widest permission first, exactly as in the task list:
 *   Administrator = own business, Department Manager = own department, Supervisor = own work
 *   center, Technician = only what is assigned to them (and, for "recent", what they completed).
 * A user without the department or work center their role needs sees nothing, never everything.
 *
 * Completed work is scoped by the work center STORED ON THE RECORD (where the work was done),
 * so it does not follow a machine that later moves to another work center.
 */
@Service
public class DashboardService {

    /** Rows per list. The full lists are the Tasks and My tasks pages. */
    public static final int ROWS = 10;

    private static final Sort SOONEST_FIRST = Sort.by("dueDate", "id");
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "completedAt", "id");
    private static final LocalDate BEGINNING = LocalDate.of(1900, 1, 1);
    private static final LocalDate NO_END = LocalDate.of(9999, 12, 31);

    /** Everything the dashboard page needs, already scoped. */
    public record Dashboard(LocalDate today, String scope,
                            Page<MaintenanceTask> overdue, Page<MaintenanceTask> upcoming,
                            Page<MaintenanceTask> mine, Page<MaintenanceRecord> recent) {
    }

    private final MaintenanceTaskRepository tasks;
    private final MaintenanceRecordRepository records;
    private final Clock clock;

    public DashboardService(MaintenanceTaskRepository tasks, MaintenanceRecordRepository records, Clock clock) {
        this.tasks = tasks;
        this.records = records;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Dashboard viewFor(AppUser user) {
        LocalDate today = LocalDate.now(clock);   // the one application clock, so "overdue" matches the task list
        Pageable soonest = PageRequest.of(0, ROWS, SOONEST_FIRST);
        return new Dashboard(today, scopeOf(user),
                openDue(user, BEGINNING, today, soonest),          // due date before today
                openDue(user, today, NO_END, soonest),             // due today or later
                tasks.openDueAssignedTo(user.getBusiness(), user, BEGINNING, NO_END, soonest),
                recent(user, PageRequest.of(0, ROWS, NEWEST_FIRST)));
    }

    /** OPEN tasks in the user's scope with from <= due date < before. */
    private Page<MaintenanceTask> openDue(AppUser user, LocalDate from, LocalDate before, Pageable p) {
        Business business = user.getBusiness();
        if (has(user, Permission.VIEW_ORG_WIDE)) {
            return tasks.openDueInBusiness(business, from, before, p);
        }
        if (has(user, Permission.VIEW_DEPARTMENT)) {
            return user.getDepartment() == null ? Page.empty(p)
                    : tasks.openDueInDepartment(business, user.getDepartment(), from, before, p);
        }
        if (has(user, Permission.VIEW_WORK_CENTER)) {
            return user.getWorkCenter() == null ? Page.empty(p)
                    : tasks.openDueInWorkCenter(business, user.getWorkCenter(), from, before, p);
        }
        return tasks.openDueAssignedTo(business, user, from, before, p);   // Technician
    }

    private Page<MaintenanceRecord> recent(AppUser user, Pageable p) {
        Business business = user.getBusiness();
        if (has(user, Permission.VIEW_ORG_WIDE)) {
            return records.recentInBusiness(business, p);
        }
        if (has(user, Permission.VIEW_DEPARTMENT)) {
            return user.getDepartment() == null ? Page.empty(p)
                    : records.recentInDepartment(business, user.getDepartment(), p);
        }
        if (has(user, Permission.VIEW_WORK_CENTER)) {
            return user.getWorkCenter() == null ? Page.empty(p)
                    : records.recentInWorkCenter(business, user.getWorkCenter(), p);
        }
        return records.recentCompletedBy(business, user, p);               // Technician: own work only
    }

    /** A short phrase for the page, so the user knows what the numbers cover. */
    private static String scopeOf(AppUser user) {
        if (has(user, Permission.VIEW_ORG_WIDE)) {
            return "your whole business";
        }
        if (has(user, Permission.VIEW_DEPARTMENT)) {
            return user.getDepartment() == null ? "nothing (you have no department)"
                    : "your department, " + user.getDepartment().getName();
        }
        if (has(user, Permission.VIEW_WORK_CENTER)) {
            return user.getWorkCenter() == null ? "nothing (you have no work center)"
                    : "your work center, " + user.getWorkCenter().getName();
        }
        return "the maintenance assigned to you";
    }

    private static boolean has(AppUser user, Permission permission) {
        return RolePermissions.has(user.getRole(), permission);
    }
}
