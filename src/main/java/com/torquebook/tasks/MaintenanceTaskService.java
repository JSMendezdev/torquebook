package com.torquebook.tasks;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Business;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.MaintenanceTaskRepository;
import com.torquebook.domain.TaskCard;
import com.torquebook.domain.TaskCardRepository;
import com.torquebook.domain.TaskStatus;
import com.torquebook.equipment.EquipmentService;
import com.torquebook.org.ConstraintErrors;
import com.torquebook.org.OrgScope;
import com.torquebook.org.Paging;
import com.torquebook.org.SearchText;
import com.torquebook.security.Permission;
import com.torquebook.security.RolePermissions;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Scheduling, cancelling and viewing maintenance tasks. Like EquipmentService, every public
 * method takes the logged-in user and checks role and scope itself.
 *
 * Scope follows the machine: a task is visible where its equipment's work center is visible.
 * Administrator = own business, Department Manager = own department, Supervisor = own work
 * center. A Technician will see tasks assigned to them; assignment arrives in Step 6, so
 * until then a Technician sees no tasks.
 */
@Service
public class MaintenanceTaskService {

    /** How far back or ahead a due date may be. Catches typos such as the wrong year. */
    public static final int MAX_DAYS_PAST = 365;
    public static final int MAX_DAYS_AHEAD = 5 * 365;

    private static final Sort BY_DUE_DATE = Sort.by("dueDate", "id");
    private static final LocalDate NO_CUT_OFF = LocalDate.of(9999, 12, 31);

    private final MaintenanceTaskRepository tasks;
    private final TaskCardRepository cards;
    private final EquipmentService equipment;
    private final OrgScope scope;
    private final Clock clock;

    public MaintenanceTaskService(MaintenanceTaskRepository tasks, TaskCardRepository cards,
                                  EquipmentService equipment, OrgScope scope, Clock clock) {
        this.tasks = tasks;
        this.cards = cards;
        this.equipment = equipment;
        this.scope = scope;
        this.clock = clock;
    }

    public LocalDate today() {
        return LocalDate.now(clock);
    }

    // ---------------- scheduling ----------------

    /**
     * Schedules a task card on a machine for a due date typed by the user. Checked here:
     *   1. the caller's role must hold SCHEDULE_MAINTENANCE (else 403);
     *   2. the machine must be in the caller's business and scope (else 404);
     *   3. retired equipment cannot get new tasks;
     *   4. the card must be an ACTIVE card of the caller's business;
     *   5. the due date must be a real date within a sensible range;
     *   6. the machine must not already have an OPEN task for this card.
     * Nothing is scheduled automatically: the card's frequency is informational.
     */
    @Transactional
    public MaintenanceTask schedule(AppUser caller, Long equipmentId, Long taskCardId, String dueDateRaw) {
        requirePermission(caller);
        Equipment machine = equipment.requireVisibleTo(caller, equipmentId);
        if (machine.isRetired()) {
            throw new TaskRuleException("Retired equipment cannot get new tasks.");
        }
        TaskCard card = taskCardId == null ? null
                : cards.findByIdAndBusiness(taskCardId, caller.getBusiness()).orElse(null);
        if (card == null || !card.isActive()) {
            throw new TaskRuleException("Choose a task card from the list.");
        }
        LocalDate dueDate = parseDueDate(dueDateRaw);
        if (tasks.existsByEquipmentAndTaskCardAndStatus(machine, card, TaskStatus.OPEN)) {
            throw alreadyOpen(card);
        }
        try {
            return tasks.saveAndFlush(new MaintenanceTask(machine, card, dueDate, caller, clock.instant()));
        } catch (DataIntegrityViolationException e) {
            // Two requests racing past the check above: the unique open_slot is the final guard.
            if (ConstraintErrors.violates(e, MaintenanceTask.UK_OPEN_SLOT)) throw alreadyOpen(card);
            throw e;
        }
    }

    private LocalDate parseDueDate(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new TaskRuleException("Due date is required.");
        }
        LocalDate date;
        try {
            date = LocalDate.parse(raw.strip()); // the browser's date box sends yyyy-MM-dd
        } catch (DateTimeParseException e) {
            throw new TaskRuleException("Enter the due date as a real date.");
        }
        LocalDate today = today();
        if (date.isBefore(today.minusDays(MAX_DAYS_PAST)) || date.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            throw new TaskRuleException("Due date must be within the last year or the next five years.");
        }
        return date;
    }

    private static TaskRuleException alreadyOpen(TaskCard card) {
        return new TaskRuleException("This machine already has an open task for card "
                + card.getCardCode() + ".");
    }

    // ---------------- cancelling ----------------

    /** Cancels an OPEN task. Same role as scheduling; the task must be in the caller's scope (else 404). */
    @Transactional
    public MaintenanceTask cancel(AppUser caller, Long taskId) {
        requirePermission(caller);
        MaintenanceTask task = requireVisibleTo(caller, taskId);
        if (!task.isOpen()) {
            throw new TaskRuleException("Only an open task can be cancelled.");
        }
        task.cancel("Cancelled by " + caller.getUsername());
        return tasks.saveAndFlush(task);
    }

    private void requirePermission(AppUser caller) {
        if (!has(caller, Permission.SCHEDULE_MAINTENANCE)) {
            throw new AccessDeniedException("Role " + caller.getRole() + " may not schedule maintenance.");
        }
    }

    // ---------------- viewing ----------------

    /** One page of the tasks this user may see, soonest due date first. */
    @Transactional(readOnly = true)
    public Page<MaintenanceTask> listVisibleTo(AppUser user, String search, TaskFilter filter, int page) {
        String pattern = SearchText.containsPattern(search);
        Pageable p = Paging.page(page, BY_DUE_DATE);
        LocalDate dueBefore = filter.onlyBeforeToday() ? today() : NO_CUT_OFF;
        Business business = user.getBusiness();
        if (has(user, Permission.VIEW_ORG_WIDE)) {
            return tasks.searchInBusiness(business, filter.statuses(), dueBefore, pattern, p);
        }
        if (has(user, Permission.VIEW_DEPARTMENT)) {
            return user.getDepartment() == null ? Page.empty(p)
                    : tasks.searchInDepartment(business, user.getDepartment(), filter.statuses(), dueBefore, pattern, p);
        }
        if (has(user, Permission.VIEW_WORK_CENTER)) {
            return user.getWorkCenter() == null ? Page.empty(p)
                    : tasks.searchInWorkCenter(business, user.getWorkCenter(), filter.statuses(), dueBefore, pattern, p);
        }
        return Page.empty(p); // TODO(Step 6): tasks assigned to this user
    }

    /**
     * One task, if this user may see it. Unknown id, another business, another department or
     * work center, or a Technician before Step 6: all throw TaskNotFoundException (404).
     */
    @Transactional(readOnly = true)
    public MaintenanceTask requireVisibleTo(AppUser user, Long id) {
        if (id == null || seesOnlyAssignedTasks(user)) { // TODO(Step 6): assigned tasks
            throw new TaskNotFoundException();
        }
        MaintenanceTask task = tasks.findByIdAndBusiness(id, user.getBusiness())
                .orElseThrow(TaskNotFoundException::new);
        if (!scope.canAccessWorkCenter(user, task.getEquipment().getWorkCenter())) {
            throw new TaskNotFoundException();
        }
        return task;
    }

    /** True for a role whose task view depends on assignment (today: the Technician). */
    public boolean seesOnlyAssignedTasks(AppUser user) {
        return !has(user, Permission.VIEW_ORG_WIDE) && !has(user, Permission.VIEW_DEPARTMENT)
                && !has(user, Permission.VIEW_WORK_CENTER);
    }

    private static boolean has(AppUser user, Permission permission) {
        return RolePermissions.has(user.getRole(), permission);
    }
}
