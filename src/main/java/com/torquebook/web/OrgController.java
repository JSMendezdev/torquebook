package com.torquebook.web;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.DepartmentRepository;
import com.torquebook.domain.WorkCenterRepository;
import com.torquebook.org.DuplicateNameException;
import com.torquebook.org.InvalidNameException;
import com.torquebook.org.OrgService;
import com.torquebook.security.Permission;
import com.torquebook.security.RolePermissions;
import java.security.Principal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class OrgController {

    private final AppUserRepository users;
    private final DepartmentRepository departments;
    private final WorkCenterRepository workCenters;
    private final OrgService org;

    public OrgController(AppUserRepository users, DepartmentRepository departments,
                         WorkCenterRepository workCenters, OrgService org) {
        this.users = users;
        this.departments = departments;
        this.workCenters = workCenters;
        this.org = org;
    }

    @PreAuthorize("hasAuthority('VIEW_ORG_WIDE')")
    @GetMapping("/org")
    String view(Principal principal, Model model) {
        AppUser me = current(principal);
        model.addAttribute("departments", departments.findByBusinessOrderByName(me.getBusiness()));
        model.addAttribute("workCenters", workCenters.findByBusinessOrderByName(me.getBusiness()));
        model.addAttribute("people", users.findByBusinessOrderByUsername(me.getBusiness()));
        model.addAttribute("canCreate", RolePermissions.has(me.getRole(), Permission.CREATE_DEPARTMENT));
        return "org";
    }

    @PreAuthorize("hasAuthority('CREATE_DEPARTMENT')")
    @PostMapping("/org/departments")
    String createDepartment(@RequestParam(defaultValue = "") String name,
                            Principal principal, RedirectAttributes flash) {
        try {
            var d = org.createDepartment(current(principal).getBusiness(), name);
            flash.addFlashAttribute("message", "Department \"" + d.getName() + "\" created.");
        } catch (InvalidNameException | DuplicateNameException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/org";
    }

    @PreAuthorize("hasAuthority('CREATE_WORK_CENTER')")
    @PostMapping("/org/work-centers")
    String createWorkCenter(@RequestParam(defaultValue = "") String name,
                            @RequestParam(required = false) Long departmentId,
                            Principal principal, RedirectAttributes flash) {
        AppUser me = current(principal);
        try {
            var dept = departmentId == null ? null : departments.findById(departmentId).orElse(null);
            var wc = org.createWorkCenter(me.getBusiness(), dept, name);
            flash.addFlashAttribute("message", "Work center \"" + wc.getName() + "\" created.");
        } catch (InvalidNameException | DuplicateNameException e) {
            flash.addFlashAttribute("error", e.getMessage());
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", "Choose a department from your business.");
        }
        return "redirect:/org";
    }

    /** The logged-in user, loaded from the database (never trusted from the request). */
    private AppUser current(Principal principal) {
        return users.findByUsername(principal.getName()).orElseThrow();
    }
}
