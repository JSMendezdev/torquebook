package com.torquebook.web;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.security.RolePermissions;
import com.torquebook.tasks.DashboardService;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {

    private final AppUserRepository users;
    private final DashboardService dashboards;

    public PageController(AppUserRepository users, DashboardService dashboards) {
        this.users = users;
        this.dashboards = dashboards;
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
        // The four lists are scoped inside DashboardService from the stored account.
        model.addAttribute("d", dashboards.viewFor(user));
        model.addAttribute("maxRows", DashboardService.ROWS);
        return "dashboard";
    }
}
