package com.torquebook.web;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.MaintenanceRecord;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.TaskStatus;
import com.torquebook.equipment.EquipmentService;
import com.torquebook.history.HistoryService;
import com.torquebook.org.SearchText;
import com.torquebook.security.Permission;
import com.torquebook.security.RolePermissions;
import com.torquebook.tasks.CompletionService;
import com.torquebook.tasks.MaintenanceTaskService;
import com.torquebook.tasks.TaskCardService;
import com.torquebook.tasks.TaskFilter;
import com.torquebook.tasks.TaskRuleException;
import java.security.Principal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Maintenance task pages. Every id that arrives here came from the browser, so none is
 * trusted: MaintenanceTaskService and EquipmentService check business and scope and answer
 * 404 for anything outside them. Role checks are on the methods and again inside the services.
 */
@Controller
public class TaskController {

    private final MaintenanceTaskService tasks;
    private final TaskCardService cards;
    private final EquipmentService equipment;
    private final CurrentUser currentUser;
    private final CompletionService completion;
    private final HistoryService history;

    public TaskController(MaintenanceTaskService tasks, TaskCardService cards,
                          EquipmentService equipment, CurrentUser currentUser,
                          CompletionService completion, HistoryService history) {
        this.completion = completion;
        this.history = history;
        this.tasks = tasks;
        this.cards = cards;
        this.equipment = equipment;
        this.currentUser = currentUser;
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/tasks")
    String list(@RequestParam(defaultValue = "") String q,
                @RequestParam(defaultValue = "0") int page,
                @RequestParam(defaultValue = "open") String show,
                Principal principal, Model model) {
        AppUser me = currentUser.require(principal);
        TaskFilter filter = TaskFilter.from(show); // unknown values mean "open"
        model.addAttribute("page", tasks.listVisibleTo(me, q, filter, page));
        model.addAttribute("q", SearchText.clean(q));
        model.addAttribute("show", filter.name().toLowerCase());
        model.addAttribute("filters", TaskFilter.values());
        model.addAttribute("today", tasks.today());
        model.addAttribute("assignedOnly", tasks.seesOnlyAssignedTasks(me));
        model.addAttribute("path", "/tasks");
        model.addAttribute("mine", false);
        return "task-list";
    }

    /** "My tasks": only the tasks assigned to the logged-in user, whatever their role. */
    @PreAuthorize("hasAuthority('VIEW_ASSIGNED')")
    @GetMapping("/tasks/mine")
    String mine(@RequestParam(defaultValue = "") String q,
                @RequestParam(defaultValue = "0") int page,
                @RequestParam(defaultValue = "open") String show,
                Principal principal, Model model) {
        AppUser me = currentUser.require(principal); // "mine" means the stored account, never a request value
        TaskFilter filter = TaskFilter.from(show);
        model.addAttribute("page", tasks.listAssignedTo(me, q, filter, page));
        model.addAttribute("q", SearchText.clean(q));
        model.addAttribute("show", filter.name().toLowerCase());
        model.addAttribute("filters", TaskFilter.values());
        model.addAttribute("today", tasks.today());
        model.addAttribute("assignedOnly", false);
        model.addAttribute("path", "/tasks/mine");
        model.addAttribute("mine", true);
        return "task-list";
    }

    // Digits only, so "/tasks/abc" is an ordinary 404, never a 500.
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/tasks/{id:[0-9]{1,18}}")
    String detail(@PathVariable Long id, Principal principal, Model model) {
        AppUser me = currentUser.require(principal);
        MaintenanceTask task = tasks.requireVisibleTo(me, id); // 404 if out of scope
        model.addAttribute("task", task);
        model.addAttribute("card", cards.requireFor(me, task.getTaskCard().getId())); // with its steps
        model.addAttribute("overdue", task.isOverdue(tasks.today()));
        model.addAttribute("canCancel", can(me, Permission.SCHEDULE_MAINTENANCE) && task.isOpen());
        model.addAttribute("canAssign", can(me, Permission.ASSIGN_MAINTENANCE) && task.isOpen());
        // The link is a convenience; CompletionService decides again when the form is used.
        model.addAttribute("canComplete", task.isOpen() && completion.mayComplete(me, task));
        MaintenanceRecord record = completion.recordOf(me, task).orElse(null); // null until completed
        model.addAttribute("record", record);
        // The history follows the record's own work center, which may differ from the task's
        // current scope, so the link is shown only when the history page would open.
        model.addAttribute("canOpenRecord", record != null && history.canSee(me, record));
        // Step 11: the task that followed this one automatically, if the user may see it.
        model.addAttribute("nextTask", record == null ? null : completion.nextTaskAfter(me, task).orElse(null));
        return "task-detail";
    }

    // ---- schedule ----

    @PreAuthorize("hasAuthority('SCHEDULE_MAINTENANCE')")
    @GetMapping("/tasks/new")
    String newForm(@RequestParam(required = false) Long equipmentId, Principal principal,
                   Model model, RedirectAttributes flash) {
        AppUser me = currentUser.require(principal);
        Equipment machine = equipment.requireVisibleTo(me, equipmentId); // 404 if out of scope or missing
        if (machine.isRetired()) {
            flash.addFlashAttribute("error", "Retired equipment cannot get new tasks.");
            return "redirect:/equipment/" + machine.getId();
        }
        return form(model, me, machine, null, "", null);
    }

    @PreAuthorize("hasAuthority('SCHEDULE_MAINTENANCE')")
    @PostMapping("/tasks")
    String schedule(@RequestParam(required = false) Long equipmentId,
                    @RequestParam(required = false) Long taskCardId,
                    @RequestParam(defaultValue = "") String dueDate,
                    Principal principal, Model model, RedirectAttributes flash) {
        AppUser me = currentUser.require(principal);
        try {
            // The service re-checks the role, the machine's scope, the card and the date.
            MaintenanceTask created = tasks.schedule(me, equipmentId, taskCardId, dueDate);
            flash.addFlashAttribute("message", "Maintenance scheduled.");
            return "redirect:/tasks/" + created.getId();
        } catch (TaskRuleException e) {
            Equipment machine = equipment.requireVisibleTo(me, equipmentId);
            return form(model, me, machine, taskCardId, dueDate, e.getMessage());
        }
    }

    private String form(Model model, AppUser me, Equipment machine, Long taskCardId,
                        String dueDate, String error) {
        model.addAttribute("machine", machine);
        model.addAttribute("cardOptions", cards.activeOptionsFor(me));
        model.addAttribute("taskCardId", taskCardId);
        model.addAttribute("dueDate", dueDate);
        model.addAttribute("error", error);
        return "task-form";
    }

    // ---- cancel ----

    @PreAuthorize("hasAuthority('SCHEDULE_MAINTENANCE')")
    @PostMapping("/tasks/{id:[0-9]{1,18}}/cancel")
    String cancel(@PathVariable Long id, Principal principal, RedirectAttributes flash) {
        try {
            tasks.cancel(currentUser.require(principal), id); // 404 if out of scope
            flash.addFlashAttribute("message", "Task cancelled.");
        } catch (TaskRuleException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/tasks/" + id;
    }

    @PreAuthorize("hasAuthority('SCHEDULE_MAINTENANCE')")
    @PostMapping("/tasks/{id:[0-9]{1,18}}/due-date")
    String reschedule(@PathVariable Long id, @RequestParam(defaultValue = "") String dueDate,
                      Principal principal, RedirectAttributes flash) {
        try {
            var task = tasks.reschedule(currentUser.require(principal), id, dueDate); // 404 if out of scope
            flash.addFlashAttribute("message", "Due date changed to " + task.getDueDate() + ".");
        } catch (TaskRuleException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/tasks/" + id;
    }

    // ---- assign (Step 6) ----

    @PreAuthorize("hasAuthority('ASSIGN_MAINTENANCE')")
    @GetMapping("/tasks/{id:[0-9]{1,18}}/assign")
    String assignForm(@PathVariable Long id, Principal principal, Model model, RedirectAttributes flash) {
        AppUser me = currentUser.require(principal);
        MaintenanceTask task = tasks.requireVisibleTo(me, id); // 404 if out of scope
        if (!task.isOpen()) {
            flash.addFlashAttribute("error", "Only an open task can be assigned.");
            return "redirect:/tasks/" + id;
        }
        return assignPage(model, me, task, null);
    }

    @PreAuthorize("hasAuthority('ASSIGN_MAINTENANCE')")
    @PostMapping("/tasks/{id:[0-9]{1,18}}/assign")
    String assign(@PathVariable Long id, @RequestParam(required = false) Long userId,
                  Principal principal, Model model, RedirectAttributes flash) {
        AppUser me = currentUser.require(principal);
        try {
            // The service re-checks the role, the task's scope and the person; 404 for ids out of scope.
            MaintenanceTask task = tasks.assign(me, id, userId);
            flash.addFlashAttribute("message", "Assigned to " + task.getAssignedTo().getDisplayName() + ".");
            return "redirect:/tasks/" + id;
        } catch (TaskRuleException e) {
            return assignPage(model, me, tasks.requireVisibleTo(me, id), e.getMessage());
        }
    }

    @PreAuthorize("hasAuthority('ASSIGN_MAINTENANCE')")
    @PostMapping("/tasks/{id:[0-9]{1,18}}/unassign")
    String unassign(@PathVariable Long id, Principal principal, RedirectAttributes flash) {
        try {
            tasks.unassign(currentUser.require(principal), id); // 404 if out of scope
            flash.addFlashAttribute("message", "Task is no longer assigned.");
        } catch (TaskRuleException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/tasks/" + id;
    }

    // ---- complete (Step 7) ----

    @PreAuthorize("hasAuthority('RECORD_COMPLETION')")
    @GetMapping("/tasks/{id:[0-9]{1,18}}/complete")
    String completeForm(@PathVariable Long id, Principal principal, Model model, RedirectAttributes flash) {
        AppUser me = currentUser.require(principal);
        MaintenanceTask task = completion.requireCompletable(me, id); // 404 if out of scope or not theirs
        if (!task.isOpen()) {
            flash.addFlashAttribute("error", notOpenMessage(task));
            return "redirect:/tasks/" + id;
        }
        return completePage(model, me, task, "", null);
    }

    /**
     * Only the notes are read from the form. Who completed the task and when are set by the
     * service from the stored account and the server clock.
     */
    @PreAuthorize("hasAuthority('RECORD_COMPLETION')")
    @PostMapping("/tasks/{id:[0-9]{1,18}}/complete")
    String complete(@PathVariable Long id, @RequestParam(defaultValue = "") String notes,
                    Principal principal, Model model, RedirectAttributes flash) {
        AppUser me = currentUser.require(principal);
        try {
            // The service re-checks the role, the scope, the status and the notes; 404 if out of scope.
            completion.complete(me, id, notes);
            String next = completion.nextTaskAfter(me, tasks.requireVisibleTo(me, id))
                    .map(t -> " The next one is scheduled for " + t.getDueDate() + ".").orElse("");
            flash.addFlashAttribute("message", "Completion recorded." + next);
            return "redirect:/tasks/" + id;
        } catch (TaskRuleException e) {
            MaintenanceTask task = completion.requireCompletable(me, id);
            if (!task.isOpen()) {
                // For example a second click: the task is already completed. Show the task, not the form.
                flash.addFlashAttribute("error", e.getMessage());
                return "redirect:/tasks/" + id;
            }
            return completePage(model, me, task, notes, e.getMessage()); // e.g. notes too long: keep what was typed
        }
    }

    private String completePage(Model model, AppUser me, MaintenanceTask task, String notes, String error) {
        model.addAttribute("task", task);
        model.addAttribute("card", cards.requireFor(me, task.getTaskCard().getId())); // with its steps
        model.addAttribute("overdue", task.isOverdue(tasks.today()));
        model.addAttribute("me", me);
        model.addAttribute("notes", notes);
        model.addAttribute("error", error);
        return "task-complete";
    }

    private static String notOpenMessage(MaintenanceTask task) {
        return task.getStatus() == TaskStatus.COMPLETED
                ? "This task has already been completed."
                : "Only an open task can be completed.";
    }

    private String assignPage(Model model, AppUser me, MaintenanceTask task, String error) {
        model.addAttribute("task", task);
        model.addAttribute("people", tasks.assigneeOptionsFor(me, task));
        model.addAttribute("currentAssigneeId", task.getAssignedTo() == null ? null : task.getAssignedTo().getId());
        model.addAttribute("error", error);
        return "task-assign";
    }

    private static boolean can(AppUser user, Permission permission) {
        return RolePermissions.has(user.getRole(), permission);
    }
}
