package com.torquebook.tasks;

import com.torquebook.domain.AuditAction;
import com.torquebook.audit.AuditLog;
import com.torquebook.domain.AppUser;
import com.torquebook.domain.MaintenanceRecord;
import com.torquebook.domain.MaintenanceRecordRepository;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.MaintenanceTaskRepository;
import com.torquebook.domain.TaskCard;
import com.torquebook.domain.TaskStatus;
import com.torquebook.org.ConstraintErrors;
import com.torquebook.org.OrgScope;
import com.torquebook.security.Permission;
import com.torquebook.security.RolePermissions;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Step 7: recording that a maintenance task was done. Like the other services, the public
 * methods take the logged-in user (loaded from the stored account) and check role and scope
 * themselves, so no controller can skip the checks.
 *
 * Who may record a completion (approved permission table and decision 7.3):
 *   - Technician: only a task assigned to them;
 *   - Supervisor: any open task in their own work center;
 *   - Administrator: any task in their own business, recorded under their own name;
 *   - Department Manager: never. The person who did the work signs off.
 */
@Service
public class CompletionService {

    private final MaintenanceTaskService taskService;
    private final MaintenanceTaskRepository tasks;
    private final MaintenanceRecordRepository records;
    private final OrgScope scope;
    private final Clock clock;
    private final AuditLog audit;

    public CompletionService(MaintenanceTaskService taskService, MaintenanceTaskRepository tasks,
                             MaintenanceRecordRepository records, OrgScope scope, Clock clock, AuditLog audit) {
        this.audit = audit;
        this.taskService = taskService;
        this.tasks = tasks;
        this.records = records;
        this.scope = scope;
        this.clock = clock;
    }

    /**
     * Records one sign-off for an OPEN task. Checked here, in this order:
     *   1. the caller's role must hold RECORD_COMPLETION (else 403);
     *   2. the task must be in the caller's business and visible to them (else 404);
     *   3. the caller must be allowed to complete THIS task (else 404, see mayComplete);
     *   4. only an OPEN task can be completed, and never one on retired equipment;
     *   5. notes are optional: trimmed, blank means none, at most 2000 characters.
     * Who completed it and when come from the stored account and the server clock, never from
     * the form.
     *
     * ATOMIC: Transactional makes the three writes (insert the record, mark the task COMPLETED,
     * create the next task) one unit. If any fails, the database rolls all back: there is
     * never a record without a completed task, or a completed task without a record.
     *
     * NEXT TASK (Step 11): see scheduleNext.
     *
     * SUBMITTING TWICE: a second click normally finds the task already COMPLETED (check 4).
     * If two requests arrive at the same moment and both pass check 4, two database rules
     * stop the second one: the unique constraint on maintenance_record.maintenance_task_id,
     * and the task's version column (optimistic locking). Either way exactly one record exists.
     */
    @Transactional
    public MaintenanceRecord complete(AppUser caller, Long taskId, String notesRaw) {
        if (!has(caller, Permission.RECORD_COMPLETION)) {
            throw new AccessDeniedException("Role " + caller.getRole() + " may not record completed maintenance.");
        }
        MaintenanceTask task = requireCompletable(caller, taskId);
        if (task.getStatus() == TaskStatus.COMPLETED) {
            throw alreadyCompleted();
        }
        if (!task.isOpen()) {
            throw new TaskRuleException("Only an open task can be completed.");
        }
        if (task.getEquipment().isRetired()) {
            throw new TaskRuleException("Maintenance cannot be recorded on retired equipment.");
        }
        String notes = cleanNotes(notesRaw);
        try {
            MaintenanceRecord record = records.saveAndFlush(new MaintenanceRecord(task, caller, clock.instant(), notes));
            task.complete();
            tasks.saveAndFlush(task);
            LocalDate nextDue = scheduleNext(task, caller);
            audit.record(caller, AuditAction.TASK_COMPLETED, MaintenanceTaskService.describe(task)
                    + (nextDue == null ? "; no next task (the card is retired)." : "; next task due " + nextDue + "."));
            return record;
        } catch (DataIntegrityViolationException e) {
            // Two requests racing past the status check: the unique constraint is the final guard.
            if (ConstraintErrors.violates(e, MaintenanceRecord.UK_TASK)) throw alreadyCompleted();
            throw e;
        } catch (OptimisticLockingFailureException e) {
            // Somebody else changed the task between our read and our save.
            throw new TaskRuleException("This task was changed by someone else just now. Open it again.");
        }
    }

    /**
     * Step 11: creates the next task for the same machine and card, due one interval of the
     * card's frequency after today (the day the work was done). It starts unassigned, so the
     * Supervisor decides who gets it. Skipped when the card has been retired.
     *
     * No permission check here on purpose: a Technician may not schedule maintenance by hand,
     * but the next task is a consequence of their sign-off, not a choice they make. Whoever
     * holds SCHEDULE_MAINTENANCE can still cancel it.
     *
     * Completing the task freed its "one open task per machine and card" slot a moment ago, in
     * this same transaction, so the new task can take it.
     */
    private LocalDate scheduleNext(MaintenanceTask completed, AppUser completedBy) {
        TaskCard card = completed.getTaskCard();
        if (!card.isActive()) {
            return null;
        }
        LocalDate due = card.getFrequency().nextAfter(LocalDate.now(clock));
        tasks.saveAndFlush(MaintenanceTask.followUp(completed, due, completedBy, clock.instant()));
        return due;
    }

    /** The task created automatically when this one was completed, if this user may see it. */
    @Transactional(readOnly = true)
    public Optional<MaintenanceTask> nextTaskAfter(AppUser user, MaintenanceTask completed) {
        return tasks.findByGeneratedFromAndBusiness(completed, user.getBusiness())
                .filter(next -> taskService.canSee(user, next));
    }

    /**
     * The task, if this user may see it AND may record its completion; otherwise
     * TaskNotFoundException (404). Used by the completion form and by complete().
     */
    @Transactional(readOnly = true)
    public MaintenanceTask requireCompletable(AppUser caller, Long taskId) {
        MaintenanceTask task = taskService.requireVisibleTo(caller, taskId); // 404: unknown, other business, out of scope
        if (!mayComplete(caller, task)) {
            throw new TaskNotFoundException();
        }
        return task;
    }

    /**
     * May this user record the completion of this task? (The task's status is a separate
     * question.) The caller must already have been allowed to see the task.
     */
    public boolean mayComplete(AppUser user, MaintenanceTask task) {
        if (!has(user, Permission.RECORD_COMPLETION)) {
            return false;                                    // Department Manager: never
        }
        if (!user.getBusiness().getId().equals(task.getBusiness().getId())) {
            return false;                                    // never another business
        }
        if (task.isAssignedTo(user)) {
            return true;                                     // the Technician's only way in
        }
        if (taskService.seesOnlyAssignedTasks(user)) {
            return false;                                    // Technician, task not assigned to them
        }
        // Supervisor: own work center. Administrator: any work center of their business.
        return scope.canAccessWorkCenter(user, task.getEquipment().getWorkCenter());
    }

    /** The completion record of a task this user was already allowed to see, if it has one. */
    @Transactional(readOnly = true)
    public Optional<MaintenanceRecord> recordOf(AppUser user, MaintenanceTask task) {
        return records.findByMaintenanceTaskAndBusiness(task, user.getBusiness());
    }

    /** Trims the notes; blank means "no notes" (stored as NULL); over 2000 characters is refused. */
    static String cleanNotes(String raw) {
        if (raw == null) {
            return null;
        }
        // A browser sends line breaks in a text box as two characters; count them as one.
        String notes = raw.replace("\r\n", "\n").strip();
        if (notes.isEmpty()) {
            return null;
        }
        if (notes.length() > MaintenanceRecord.NOTES_LENGTH) {
            throw new TaskRuleException("Notes must be " + MaintenanceRecord.NOTES_LENGTH + " characters or fewer.");
        }
        return notes;
    }

    private static TaskRuleException alreadyCompleted() {
        return new TaskRuleException("This task has already been completed.");
    }

    private static boolean has(AppUser user, Permission permission) {
        return RolePermissions.has(user.getRole(), permission);
    }
}
