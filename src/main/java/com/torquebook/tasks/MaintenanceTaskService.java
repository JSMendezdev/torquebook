package com.torquebook.tasks;

import com.torquebook.domain.AuditAction;
import com.torquebook.audit.AuditLog;
import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Business;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.MaintenanceTaskRepository;
import com.torquebook.domain.Option;
import com.torquebook.domain.Role;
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
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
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
 * center. A Technician sees only the tasks assigned to them.
 */
@Service
public class MaintenanceTaskService {

    /** How far back or ahead a due date may be. Catches typos such as the wrong year. */
    public static final int MAX_DAYS_PAST = 365;
    public static final int MAX_DAYS_AHEAD = 5 * 365;

    private static final Sort BY_DUE_DATE = Sort.by("dueDate", "id");
    private static final LocalDate NO_CUT_OFF = LocalDate.of(9999, 12, 31);

    /** Roles that can be given a task (decision 6.1): the people who do the work. */
    private static final Set<Role> ASSIGNABLE_ROLES = EnumSet.of(Role.TECHNICIAN, Role.WORK_CENTER_SUPERVISOR);

    private final MaintenanceTaskRepository tasks;
    private final TaskCardRepository cards;
    private final EquipmentService equipment;
    private final OrgScope scope;
    private final AppUserRepository users;
    private final Clock clock;
    private final AuditLog audit;

    public MaintenanceTaskService(MaintenanceTaskRepository tasks, TaskCardRepository cards,
                                  EquipmentService equipment, OrgScope scope,
                                  AppUserRepository users, Clock clock, AuditLog audit) {
        this.audit = audit;
        this.tasks = tasks;
        this.cards = cards;
        this.users = users;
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
     * This is scheduling by hand. After a completion the next task is created automatically
     * from the card's frequency (CompletionService, step 11).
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
        MaintenanceTask saved;
        try {
            saved = tasks.saveAndFlush(new MaintenanceTask(machine, card, dueDate, caller, clock.instant()));
        } catch (DataIntegrityViolationException e) {
            // Two requests racing past the check above: the unique open_slot is the final guard.
            if (ConstraintErrors.violates(e, MaintenanceTask.UK_OPEN_SLOT)) throw alreadyOpen(card);
            throw e;
        }
        audit.record(caller, AuditAction.TASK_SCHEDULED, describe(saved) + ", due " + dueDate + ".");
        return saved;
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
        MaintenanceTask saved = tasks.saveAndFlush(task);
        audit.record(caller, AuditAction.TASK_CANCELLED, describe(saved) + ".");
        return saved;
    }

    // ---------------- changing the due date ----------------

    /**
     * Moves the due date of an OPEN task. Same role as scheduling (SCHEDULE_MAINTENANCE), same
     * scope (else 404) and the same date rules as a new task. The old date is not lost: the
     * audit log line names both.
     */
    @Transactional
    public MaintenanceTask reschedule(AppUser caller, Long taskId, String dueDateRaw) {
        requirePermission(caller);
        MaintenanceTask task = requireVisibleTo(caller, taskId);
        if (!task.isOpen()) {
            throw new TaskRuleException("Only an open task can get a new due date.");
        }
        LocalDate dueDate = parseDueDate(dueDateRaw);
        LocalDate old = task.getDueDate();
        if (dueDate.equals(old)) {
            throw new TaskRuleException("That is already the due date.");
        }
        task.reschedule(dueDate);
        MaintenanceTask saved = tasks.saveAndFlush(task);
        audit.record(caller, AuditAction.TASK_RESCHEDULED, describe(saved) + ", due date moved from " + old
                + " to " + dueDate + ".");
        return saved;
    }

    /** "Task 12: TC-001 on EQ-001", for the audit log. */
    static String describe(MaintenanceTask task) {
        return "Task " + task.getId() + ": " + task.getTaskCard().getCardCode() + " on "
                + task.getEquipment().getEquipmentCode();
    }

    private void requirePermission(AppUser caller) {
        if (!has(caller, Permission.SCHEDULE_MAINTENANCE)) {
            throw new AccessDeniedException("Role " + caller.getRole() + " may not schedule maintenance.");
        }
    }

    // ---------------- assigning (Step 6) ----------------

    /**
     * Gives an OPEN task to one person, replacing any earlier assignee. Checked here:
     *   1. the caller's role must hold ASSIGN_MAINTENANCE (else 403): Administrator,
     *      Department Manager, Supervisor;
     *   2. the task must be in the caller's business and scope (else 404);
     *   3. the user id, which came from the browser, must be a person the caller may see
     *      (else 404: unknown, another business, or outside the caller's scope);
     *   4. only an OPEN task can be assigned;
     *   5. the person must be eligible: enabled, a Technician or Supervisor, and a member of
     *      the work center of the task's machine.
     * A Supervisor may assign a task to themselves.
     */
    @Transactional
    public MaintenanceTask assign(AppUser caller, Long taskId, Long userId) {
        requireAssignPermission(caller);
        MaintenanceTask task = requireVisibleTo(caller, taskId);
        // Looked up within the caller's business, so another business's person is never loaded.
        AppUser assignee = userId == null ? null
                : users.findByIdAndBusiness(userId, caller.getBusiness()).orElse(null);
        if (assignee == null || !scope.canAccessUser(caller, assignee)) {
            throw new AssigneeNotFoundException();
        }
        if (!task.isOpen()) {
            throw new TaskRuleException("Only an open task can be assigned.");
        }
        if (!isEligible(assignee, task)) {
            throw new TaskRuleException("Choose a person from the list: an active Technician or Supervisor"
                    + " of the machine's work center.");
        }
        task.assign(assignee, caller, clock.instant());
        MaintenanceTask saved = tasks.saveAndFlush(task);
        audit.record(caller, AuditAction.TASK_ASSIGNED, describe(saved) + " to " + assignee.getUsername() + ".");
        return saved;
    }

    /** Removes the assignee of an OPEN task. Same role and scope as assigning. */
    @Transactional
    public MaintenanceTask unassign(AppUser caller, Long taskId) {
        requireAssignPermission(caller);
        MaintenanceTask task = requireVisibleTo(caller, taskId);
        if (!task.isOpen()) {
            throw new TaskRuleException("Only an open task can be unassigned.");
        }
        task.unassign();
        MaintenanceTask saved = tasks.saveAndFlush(task);
        audit.record(caller, AuditAction.TASK_UNASSIGNED, describe(saved) + ".");
        return saved;
    }

    /** The people who can be given this task: id and name only, capped. Empty unless the caller may assign. */
    @Transactional(readOnly = true)
    public List<Option> assigneeOptionsFor(AppUser caller, MaintenanceTask task) {
        if (!has(caller, Permission.ASSIGN_MAINTENANCE)) return List.of();
        return users.assigneeOptions(task.getBusiness(), task.getEquipment().getWorkCenter(),
                ASSIGNABLE_ROLES, Paging.dropdown());
    }

    private static boolean isEligible(AppUser person, MaintenanceTask task) {
        return person.isEnabled()
                && ASSIGNABLE_ROLES.contains(person.getRole())
                && person.getWorkCenter() != null
                && person.getWorkCenter().getId().equals(task.getEquipment().getWorkCenter().getId());
    }

    private void requireAssignPermission(AppUser caller) {
        if (!has(caller, Permission.ASSIGN_MAINTENANCE)) {
            throw new AccessDeniedException("Role " + caller.getRole() + " may not assign maintenance.");
        }
    }

    /** One page of the tasks assigned to this user ("My tasks"), soonest due first. */
    @Transactional(readOnly = true)
    public Page<MaintenanceTask> listAssignedTo(AppUser user, String search, TaskFilter filter, int page) {
        LocalDate dueBefore = filter.onlyBeforeToday() ? today() : NO_CUT_OFF;
        return tasks.searchAssignedTo(user.getBusiness(), user, filter.statuses(), dueBefore,
                SearchText.containsPattern(search), Paging.page(page, BY_DUE_DATE));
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
        // Technician: only the tasks assigned to them.
        return tasks.searchAssignedTo(business, user, filter.statuses(), dueBefore, pattern, p);
    }

    /**
     * One task, if this user may see it. Unknown id, another business, another department or
     * work center, or (for a Technician) a task assigned to someone else or to nobody: all
     * throw TaskNotFoundException (404).
     */
    @Transactional(readOnly = true)
    public MaintenanceTask requireVisibleTo(AppUser user, Long id) {
        if (id == null) {
            throw new TaskNotFoundException();
        }
        MaintenanceTask task = tasks.findByIdAndBusiness(id, user.getBusiness())
                .orElseThrow(TaskNotFoundException::new);
        if (!canSee(user, task)) {
            throw new TaskNotFoundException();
        }
        return task;
    }

    /**
     * May this user open this task's page? In scope by the machine's work center, or assigned
     * to this user (the Technician's way in). The task must already be from the user's business.
     */
    public boolean canSee(AppUser user, MaintenanceTask task) {
        return user.getBusiness().getId().equals(task.getBusiness().getId())
                && (scope.canAccessWorkCenter(user, task.getEquipment().getWorkCenter()) || task.isAssignedTo(user));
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
