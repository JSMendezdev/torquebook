package com.torquebook.web;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Equipment;
import com.torquebook.equipment.EquipmentService;
import com.torquebook.domain.MaintenanceRecord;
import com.torquebook.history.HistoryFilterException;
import com.torquebook.history.HistoryService;
import com.torquebook.tasks.MaintenanceTaskService;
import java.security.Principal;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Step 8: maintenance history pages (and Step 10: one machine's history). Read-only: this controller has no POST routes, so
 * nothing here can change or delete a record. Every logged-in user may open the pages;
 * HistoryService decides which records they see and answers 404 for anything else.
 */
@Controller
public class HistoryController {

    private final HistoryService history;
    private final MaintenanceTaskService tasks;
    private final CurrentUser currentUser;
    private final EquipmentService equipment;

    public HistoryController(HistoryService history, MaintenanceTaskService tasks, CurrentUser currentUser,
                             EquipmentService equipment) {
        this.equipment = equipment;
        this.history = history;
        this.tasks = tasks;
        this.currentUser = currentUser;
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/history")
    String list(@RequestParam(defaultValue = "") String q,
                @RequestParam(defaultValue = "") String from,
                @RequestParam(defaultValue = "") String to,
                @RequestParam(defaultValue = "0") int page,
                Principal principal, Model model) {
        AppUser me = currentUser.require(principal);
        return listPage(model, me, null, q, from, to, page);
    }

    /**
     * Step 10: the history of one machine. Two checks: the machine must be one this user may
     * see (404 otherwise, exactly like the machine's own page), and the records are then
     * limited by the user's history scope, exactly like the main list.
     */
    @PreAuthorize("hasAuthority('VIEW_EQUIPMENT')")
    @GetMapping("/equipment/{id:[0-9]{1,18}}/history")
    String forEquipment(@PathVariable Long id,
                        @RequestParam(defaultValue = "") String q,
                        @RequestParam(defaultValue = "") String from,
                        @RequestParam(defaultValue = "") String to,
                        @RequestParam(defaultValue = "0") int page,
                        Principal principal, Model model) {
        AppUser me = currentUser.require(principal);
        Equipment machine = equipment.requireVisibleTo(me, id); // 404 if out of scope
        return listPage(model, me, machine, q, from, to, page);
    }

    /** Fills the list page; machine is null for the main history list. */
    private String listPage(Model model, AppUser me, Equipment machine, String q, String from, String to, int page) {
        Page<MaintenanceRecord> result;
        try {
            result = machine == null ? history.listVisibleTo(me, q, from, to, page)
                    : history.listForEquipment(me, machine, q, from, to, page);
        } catch (HistoryFilterException e) {
            model.addAttribute("error", e.getMessage());
            result = Page.empty();
        }
        model.addAttribute("machine", machine);
        model.addAttribute("path", machine == null ? "/history" : "/equipment/" + machine.getId() + "/history");
        HistoryService.Filter f = HistoryService.cleanFilter(q, from, to);
        model.addAttribute("page", result);
        model.addAttribute("q", f.q());
        model.addAttribute("from", f.from());
        model.addAttribute("to", f.to());
        model.addAttribute("filtered", !f.q().isEmpty() || !from.isBlank() || !to.isBlank());
        model.addAttribute("ownWorkOnly", history.seesOnlyOwnWork(me));
        return "history-list";
    }

    // Digits only, so "/history/abc" is an ordinary 404, never a 500.
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/history/{id:[0-9]{1,18}}")
    String detail(@PathVariable Long id, Principal principal, Model model) {
        AppUser me = currentUser.require(principal);
        MaintenanceRecord r = history.requireVisibleTo(me, id); // 404 if out of scope
        model.addAttribute("r", r);
        // The task page follows the machine's CURRENT scope, which may differ from the record's,
        // so the link is shown only when that page would open for this user.
        model.addAttribute("canOpenTask", tasks.canSee(me, r.getMaintenanceTask()));
        return "history-detail";
    }
}
