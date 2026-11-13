package com.torquebook.web;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Equipment;
import com.torquebook.equipment.EquipmentService;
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
                Principal principal, Model model) {
        AppUser me = currentUser.require(principal);
        model.addAttribute("page", equipment.listVisibleTo(me, q, StatusFilter.CURRENT, page));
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
        model.addAttribute("e", equipment.requireVisibleTo(me, id)); // 404 if out of scope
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
