package com.torquebook.web;

import com.torquebook.domain.AppUser;
import com.torquebook.equipment.EquipmentService;
import com.torquebook.equipment.StatusFilter;
import com.torquebook.org.SearchText;
import java.security.Principal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Equipment pages. The role check is on each method; which machines a user may see or change
 * is decided by EquipmentService from the stored account (scope is in the database query).
 */
@Controller
public class EquipmentController {

    private final EquipmentService equipment;
    private final CurrentUser currentUser;

    public EquipmentController(EquipmentService equipment, CurrentUser currentUser) {
        this.equipment = equipment;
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
}
