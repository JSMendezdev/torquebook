package com.torquebook.web;

import com.torquebook.accounts.AccountRuleException;
import com.torquebook.accounts.PasswordRules;
import com.torquebook.accounts.UserAccountService;
import com.torquebook.accounts.UserImportException;
import com.torquebook.accounts.UserImportService;
import com.torquebook.accounts.UserChange;
import com.torquebook.domain.AppUser;
import com.torquebook.domain.Role;
import com.torquebook.org.DuplicateNameException;
import com.torquebook.org.InvalidNameException;
import com.torquebook.org.OrgScope;
import com.torquebook.org.SearchText;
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
 * User management pages (Step 9), Administrator only. The annotation is the first check;
 * UserAccountService checks the stored role again and keeps everything inside the caller's
 * business. A typed password is never sent back to the page.
 */
@Controller
@PreAuthorize("hasAuthority('MANAGE_USERS')")
public class UserAdminController {

    private final UserAccountService accounts;
    private final OrgScope scope;
    private final CurrentUser currentUser;
    private final UserImportService importer;

    public UserAdminController(UserAccountService accounts, OrgScope scope, CurrentUser currentUser,
                               UserImportService importer) {
        this.importer = importer;
        this.accounts = accounts;
        this.scope = scope;
        this.currentUser = currentUser;
    }

    @GetMapping("/admin/users")
    String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page,
                Principal principal, Model model) {
        model.addAttribute("page", accounts.list(currentUser.require(principal), q, page));
        model.addAttribute("q", SearchText.clean(q));
        return "admin-users";
    }

    // ---- import many at once ----

    @GetMapping("/admin/users/import")
    String importForm(Model model) {
        model.addAttribute("rows", "");
        model.addAttribute("maxRows", UserImportService.MAX_ROWS);
        return "admin-users-import";
    }

    /**
     * On success the result page is rendered directly (no redirect), because it shows the
     * temporary passwords exactly once and they must not be parked in the session meanwhile.
     * Every page is sent with "Cache-Control: no-store", so the browser does not keep it.
     */
    @PostMapping("/admin/users/import")
    String importUsers(@RequestParam(defaultValue = "") String rows, Principal principal, Model model) {
        try {
            model.addAttribute("created", importer.importUsers(currentUser.require(principal), rows));
            return "admin-users-imported";
        } catch (UserImportException e) {
            model.addAttribute("errors", e.getErrors());
            model.addAttribute("rows", rows);                   // what was pasted is kept
            model.addAttribute("maxRows", UserImportService.MAX_ROWS);
            return "admin-users-import";
        }
    }

    @GetMapping("/admin/users/new")
    String newForm(Principal principal, Model model) {
        return form(model, currentUser.require(principal), UserForm.blank(), null, null);
    }

    @PostMapping("/admin/users")
    String create(@RequestParam(defaultValue = "") String username,
                  @RequestParam(defaultValue = "") String displayName,
                  @RequestParam(defaultValue = "") String role,
                  @RequestParam(required = false) Long departmentId,
                  @RequestParam(required = false) Long workCenterId,
                  @RequestParam(defaultValue = "") String password,
                  Principal principal, Model model, RedirectAttributes flash) {
        AppUser me = currentUser.require(principal);
        UserForm typed = new UserForm(username, displayName, role, departmentId, workCenterId);
        try {
            AppUser created = accounts.create(me, typed.toInput(), password);
            flash.addFlashAttribute("message", "User \"" + created.getUsername() + "\" created."
                    + " They must choose their own password at first login.");
            return "redirect:/admin/users/" + created.getId() + "/edit";
        } catch (InvalidNameException | DuplicateNameException | AccountRuleException e) {
            return form(model, me, typed, null, e.getMessage());
        }
    }

    @GetMapping("/admin/users/{id:[0-9]{1,18}}/edit")
    String editForm(@PathVariable Long id, Principal principal, Model model) {
        AppUser me = currentUser.require(principal);
        return form(model, me, UserForm.of(accounts.require(me, id)), id, null); // 404 outside the business
    }

    @PostMapping("/admin/users/{id:[0-9]{1,18}}")
    String update(@PathVariable Long id,
                  @RequestParam(defaultValue = "") String displayName,
                  @RequestParam(defaultValue = "") String role,
                  @RequestParam(required = false) Long departmentId,
                  @RequestParam(required = false) Long workCenterId,
                  Principal principal, Model model, RedirectAttributes flash) {
        AppUser me = currentUser.require(principal);
        AppUser target = accounts.require(me, id);
        UserForm typed = new UserForm(target.getUsername(), displayName, role, departmentId, workCenterId);
        try {
            UserChange change = accounts.update(me, id, typed.toInput());
            flash.addFlashAttribute("message", "Changes saved." + unassignedNote(change.unassignedTasks()));
            return "redirect:/admin/users/" + id + "/edit";
        } catch (InvalidNameException | AccountRuleException e) {
            return form(model, me, typed, id, e.getMessage());
        }
    }

    @PostMapping("/admin/users/{id:[0-9]{1,18}}/disable")
    String disable(@PathVariable Long id, Principal principal, RedirectAttributes flash) {
        try {
            UserChange change = accounts.disable(currentUser.require(principal), id);
            flash.addFlashAttribute("message", "Account \"" + change.user().getUsername() + "\" disabled."
                    + unassignedNote(change.unassignedTasks()));
        } catch (AccountRuleException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/users/" + id + "/edit";
    }

    @PostMapping("/admin/users/{id:[0-9]{1,18}}/enable")
    String enable(@PathVariable Long id, Principal principal, RedirectAttributes flash) {
        AppUser enabled = accounts.enable(currentUser.require(principal), id);
        flash.addFlashAttribute("message", "Account \"" + enabled.getUsername() + "\" enabled.");
        return "redirect:/admin/users/" + id + "/edit";
    }

    @PostMapping("/admin/users/{id:[0-9]{1,18}}/password")
    String resetPassword(@PathVariable Long id, @RequestParam(defaultValue = "") String password,
                         Principal principal, RedirectAttributes flash) {
        try {
            AppUser target = accounts.resetPassword(currentUser.require(principal), id, password);
            flash.addFlashAttribute("message", "Temporary password set for \"" + target.getUsername()
                    + "\". They must choose their own at next login.");
        } catch (AccountRuleException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/users/" + id + "/edit";
    }

    /** Fills the shared form page. editingId is null when creating an account. */
    private String form(Model model, AppUser me, UserForm form, Long editingId, String error) {
        model.addAttribute("form", form);
        model.addAttribute("editingId", editingId);
        model.addAttribute("roles", Role.values());
        model.addAttribute("departmentOptions", scope.departmentOptionsFor(me));
        model.addAttribute("workCenterOptions", scope.workCenterOptionsFor(me));
        model.addAttribute("minPassword", PasswordRules.MIN_LENGTH);
        if (editingId != null) {
            AppUser target = accounts.require(me, editingId);
            model.addAttribute("target", target);
            model.addAttribute("isSelf", target.getId().equals(me.getId()));
        }
        if (error != null) {
            model.addAttribute("error", error);
        }
        return "admin-user-form";
    }

    private static String unassignedNote(int n) {
        return n == 0 ? "" : " " + n + " open task" + (n == 1 ? " was" : "s were") + " unassigned.";
    }
}
