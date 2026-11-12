package com.torquebook.web;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.DepartmentRepository;
import com.torquebook.org.DuplicateNameException;
import com.torquebook.org.InvalidNameException;
import com.torquebook.org.OrgScope;
import com.torquebook.org.OrgService;
import com.torquebook.org.SearchText;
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

/**
 * Organization pages. Each list is one page of results, searched and limited to the user's
 * scope by the database (OrgScope). The role check is on the method; scope is in the query.
 */
@Controller
public class OrgController {

    private static final String CAN_VIEW =
            "hasAnyAuthority('VIEW_ORG_WIDE', 'VIEW_DEPARTMENT', 'VIEW_WORK_CENTER')";

    private final AppUserRepository users;
    private final DepartmentRepository departments;
    private final OrgService org;
    private final OrgScope scope;

    public OrgController(AppUserRepository users, DepartmentRepository departments,
                         OrgService org, OrgScope scope) {
        this.users = users;
        this.departments = departments;
        this.org = org;
        this.scope = scope;
    }

    /** A small menu page; it loads no lists. */
    @PreAuthorize(CAN_VIEW)
    @GetMapping("/org")
    String menu() {
        return "org";
    }

    @PreAuthorize(CAN_VIEW)
    @GetMapping("/org/departments")
    String departments(@RequestParam(defaultValue = "") String q,
                       @RequestParam(defaultValue = "0") int page,
                       Principal principal, Model model) {
        AppUser me = current(principal);
        model.addAttribute("page", scope.departmentsVisibleTo(me, q, page));
        model.addAttribute("q", SearchText.clean(q));
        model.addAttribute("canCreate", RolePermissions.has(me.getRole(), Permission.CREATE_DEPARTMENT));
        return "org-departments";
    }

    @PreAuthorize(CAN_VIEW)
    @GetMapping("/org/work-centers")
    String workCenters(@RequestParam(defaultValue = "") String q,
                       @RequestParam(defaultValue = "0") int page,
                       Principal principal, Model model) {
        AppUser me = current(principal);
        boolean canCreate = RolePermissions.has(me.getRole(), Permission.CREATE_WORK_CENTER);
        model.addAttribute("page", scope.workCentersVisibleTo(me, q, page));
        model.addAttribute("q", SearchText.clean(q));
        model.addAttribute("canCreate", canCreate);
        if (canCreate) {
            model.addAttribute("departmentOptions", scope.departmentOptionsFor(me));
        }
        return "org-work-centers";
    }

    @PreAuthorize(CAN_VIEW)
    @GetMapping("/org/people")
    String people(@RequestParam(defaultValue = "") String q,
                  @RequestParam(defaultValue = "0") int page,
                  Principal principal, Model model) {
        AppUser me = current(principal);
        model.addAttribute("page", scope.usersVisibleTo(me, q, page));
        model.addAttribute("q", SearchText.clean(q));
        return "org-people";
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
        return "redirect:/org/departments";
    }

    @PreAuthorize("hasAuthority('CREATE_WORK_CENTER')")
    @PostMapping("/org/work-centers")
    String createWorkCenter(@RequestParam(defaultValue = "") String name,
                            @RequestParam(required = false) Long departmentId,
                            Principal principal, RedirectAttributes flash) {
        AppUser me = current(principal);
        // The id came from the browser, so it is checked here, not trusted: the department must
        // exist AND be one this user may reach (own business, inside their scope).
        var dept = departmentId == null ? null : departments.findById(departmentId).orElse(null);
        if (dept == null || !scope.canAccessDepartment(me, dept)) {
            flash.addFlashAttribute("error", "Choose a department from your business.");
            return "redirect:/org/work-centers";
        }
        try {
            var wc = org.createWorkCenter(me.getBusiness(), dept, name);
            flash.addFlashAttribute("message", "Work center \"" + wc.getName() + "\" created.");
        } catch (InvalidNameException | DuplicateNameException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/org/work-centers";
    }

    /** The logged-in user, loaded from the database (never trusted from the request). */
    private AppUser current(Principal principal) {
        return users.findByUsername(principal.getName()).orElseThrow();
    }
}
