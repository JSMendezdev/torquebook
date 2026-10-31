package com.torquebook.web;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.security.Permission;
import com.torquebook.security.RolePermissions;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {

    private final AppUserRepository users;

    public PageController(AppUserRepository users) {
        this.users = users;
    }

    @GetMapping("/login")
    String login() {
        return "login"; // templates/login.html
    }

    @GetMapping("/")
    String root() {
        return "redirect:/dashboard";
    }

    @GetMapping("/dashboard")
    String dashboard(Principal principal, Model model) {
        // Role comes from the stored account, not from anything the browser sent.
        AppUser user = users.findByUsername(principal.getName()).orElseThrow();
        model.addAttribute("user", user);
        model.addAttribute("permissions", RolePermissions.forRole(user.getRole()));
        model.addAttribute("canViewOrg", RolePermissions.has(user.getRole(), Permission.VIEW_ORG_WIDE)
                || RolePermissions.has(user.getRole(), Permission.VIEW_DEPARTMENT)
                || RolePermissions.has(user.getRole(), Permission.VIEW_WORK_CENTER));
        return "dashboard";
    }
}
