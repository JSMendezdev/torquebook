package com.torquebook.web;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Equipment;
import com.torquebook.equipment.EquipmentHasOpenTasksException;
import com.torquebook.equipment.EquipmentLockedException;
import com.torquebook.equipment.EquipmentService;
import com.torquebook.equipment.RetireResult;
import com.torquebook.equipment.StatusFilter;
import com.torquebook.equipment.WorkCenterNotAllowedException;
import com.torquebook.org.DuplicateNameException;
import com.torquebook.org.InvalidNameException;
import com.torquebook.org.OrgScope;
import com.torquebook.org.SearchText;
import com.torquebook.security.Permission;
import com.torquebook.security.RolePermissions;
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
 * Equipment pages. The role check is on each method; which machines a user may see or change
 * is decided by EquipmentService from the stored account (scope is in the database query).
 */
@Controller
public class EquipmentController {

    private final EquipmentService equipment;
    private final OrgScope scope;
    private final CurrentUser currentUser;

    public EquipmentController(EquipmentService equipment, OrgScope scope, CurrentUser currentUser) {
        this.equipment = equipment;
        this.scope = scope;
        this.currentUser = currentUser;
    }

    @PreAuthorize("hasAuthority('VIEW_EQUIPMENT')")
    @GetMapping("/equipment")
    String list(@RequestParam(defaultValue = "") String q,
                @RequestParam(defaultValue = "0") int page,
                @RequestParam(defaultValue = "current") String show,
                Principal principal, Model model) {
        AppUser me = currentUser.require(principal);
        StatusFilter filter = StatusFilter.from(show); // unknown values mean "current"
        model.addAttribute("page", equipment.listVisibleTo(me, q, filter, page));
        model.addAttribute("show", filter.name().toLowerCase());
        model.addAttribute("filters", StatusFilter.values());
        model.addAttribute("q", SearchText.clean(q));
        model.addAttribute("assignedOnly", equipment.seesOnlyAssignedEquipment(me));
        model.addAttribute("canRegister", can(me, Permission.REGISTER_EQUIPMENT));
        return "equipment-list";
    }

    // The pattern only matches digits, so "/equipment/abc" is an ordinary 404, never a 500.
    @PreAuthorize("hasAuthority('VIEW_EQUIPMENT')")
    @GetMapping("/equipment/{id:[0-9]{1,18}}")
    String detail(@PathVariable Long id, Principal principal, Model model) {
        AppUser me = currentUser.require(principal);
        Equipment e = equipment.requireVisibleTo(me, id); // 404 if out of scope
        model.addAttribute("e", e);
        model.addAttribute("canEdit", can(me, Permission.EDIT_EQUIPMENT) && !e.isRetired());
        model.addAttribute("canRetire", can(me, Permission.RETIRE_EQUIPMENT) && !e.isRetired());
        model.addAttribute("canSchedule", can(me, Permission.SCHEDULE_MAINTENANCE) && !e.isRetired());
        return "equipment-detail";
    }

    // ---- register (Part C1) ----

    @PreAuthorize("hasAuthority('REGISTER_EQUIPMENT')")
    @GetMapping("/equipment/new")
    String newForm(Principal principal, Model model) {
        return form(model, currentUser.require(principal), EquipmentForm.blank(), null, null);
    }

    @PreAuthorize("hasAuthority('REGISTER_EQUIPMENT')")
    @PostMapping("/equipment")
    String register(@RequestParam(required = false) Long workCenterId,
                    @RequestParam(defaultValue = "") String name,
                    @RequestParam(defaultValue = "") String equipmentCode,
                    @RequestParam(defaultValue = "") String manufacturer,
                    @RequestParam(defaultValue = "") String model,
                    @RequestParam(defaultValue = "") String serialNumber,
                    Principal principal, Model pageModel, RedirectAttributes flash) {
        AppUser me = currentUser.require(principal);
        EquipmentForm typed = new EquipmentForm(workCenterId, name, equipmentCode, manufacturer,
                model, serialNumber, "ACTIVE");
        try {
            // The service re-checks the role and the work center id; see EquipmentService.register.
            Equipment created = equipment.register(me, workCenterId, typed.toInput());
            flash.addFlashAttribute("message", "Equipment \"" + created.getEquipmentCode() + "\" registered.");
            return "redirect:/equipment/" + created.getId();
        } catch (InvalidNameException | DuplicateNameException | WorkCenterNotAllowedException e) {
            return form(pageModel, me, typed, null, e.getMessage()); // show the form again, input kept
        }
    }

    // ---- edit and move (Part C2) ----

    @PreAuthorize("hasAuthority('EDIT_EQUIPMENT')")
    @GetMapping("/equipment/{id:[0-9]{1,18}}/edit")
    String editForm(@PathVariable Long id, Principal principal, Model model, RedirectAttributes flash) {
        AppUser me = currentUser.require(principal);
        Equipment e = equipment.requireVisibleTo(me, id); // 404 if out of scope
        if (e.isRetired()) {
            flash.addFlashAttribute("error", "Retired equipment cannot be changed.");
            return "redirect:/equipment/" + id;
        }
        return form(model, me, EquipmentForm.of(e), id, null);
    }

    @PreAuthorize("hasAuthority('EDIT_EQUIPMENT')")
    @PostMapping("/equipment/{id:[0-9]{1,18}}")
    String update(@PathVariable Long id,
                  @RequestParam(required = false) Long workCenterId,
                  @RequestParam(defaultValue = "") String name,
                  @RequestParam(defaultValue = "") String equipmentCode,
                  @RequestParam(defaultValue = "") String manufacturer,
                  @RequestParam(defaultValue = "") String model,
                  @RequestParam(defaultValue = "") String serialNumber,
                  @RequestParam(defaultValue = "") String status,
                  Principal principal, Model pageModel, RedirectAttributes flash) {
        AppUser me = currentUser.require(principal);
        EquipmentForm typed = new EquipmentForm(workCenterId, name, equipmentCode, manufacturer,
                model, serialNumber, status);
        try {
            // The service checks the role, the machine's current work center AND the new one.
            equipment.update(me, id, workCenterId, typed.toInput(), status);
            flash.addFlashAttribute("message", "Changes saved.");
            return "redirect:/equipment/" + id;
        } catch (EquipmentLockedException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/equipment/" + id;
        } catch (InvalidNameException | DuplicateNameException | WorkCenterNotAllowedException
                 | EquipmentHasOpenTasksException e) {
            return form(pageModel, me, typed, id, e.getMessage());
        }
    }

    // ---- retire (Part C3) ----

    @PreAuthorize("hasAuthority('RETIRE_EQUIPMENT')")
    @PostMapping("/equipment/{id:[0-9]{1,18}}/retire")
    String retire(@PathVariable Long id, Principal principal, RedirectAttributes flash) {
        try {
            RetireResult r = equipment.retire(currentUser.require(principal), id); // 404 if out of scope
            int n = r.cancelledTasks();
            flash.addFlashAttribute("message", "Equipment \"" + r.equipment().getEquipmentCode() + "\" retired."
                    + (n == 0 ? "" : " " + n + " open task" + (n == 1 ? " was" : "s were") + " cancelled."));
        } catch (EquipmentLockedException e) {
            flash.addFlashAttribute("error", "This equipment is already retired.");
        }
        return "redirect:/equipment/" + id;
    }

    /** Fills the shared form page. editingId is null when registering a new machine. */
    private String form(Model model, AppUser me, EquipmentForm form, Long editingId, String error) {
        model.addAttribute("form", form);
        model.addAttribute("editingId", editingId);
        model.addAttribute("workCenterOptions", scope.workCenterOptionsFor(me));
        model.addAttribute("error", error);
        return "equipment-form";
    }

    private static boolean can(AppUser user, Permission permission) {
        return RolePermissions.has(user.getRole(), permission);
    }
}
