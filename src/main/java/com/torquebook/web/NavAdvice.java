package com.torquebook.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Gives every page the facts the shared navigation header needs. A @ControllerAdvice runs for
 * all controllers, so no controller has to remember to do this. The answers come from the
 * authorities built from the stored role at login, never from the request.
 *
 * Hiding a link is only tidiness: every route still has its own server-side check.
 */
@ControllerAdvice
public class NavAdvice {

    /** What the header shows. Null when nobody is logged in (the login page has no header). */
    public record Nav(String username, boolean canViewOrg, boolean canViewEquipment,
                      boolean canSeeAdminPage, boolean canSeeAuditLog) {
    }

    @ModelAttribute("nav")
    Nav nav(Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return null;
        }
        Set<String> has = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
        boolean org = has.contains("VIEW_ORG_WIDE") || has.contains("VIEW_DEPARTMENT")
                || has.contains("VIEW_WORK_CENTER");
        return new Nav(auth.getName(), org, has.contains("VIEW_EQUIPMENT"), has.contains("MANAGE_USERS"),
                has.contains("VIEW_AUDIT_LOG"));
    }

    /**
     * Which part of the application the requested page belongs to, so the menu can mark the
     * link of the page you are on. It only chooses a highlight; it gives no access to anything.
     * The longer address is tested first: "/tasks/mine" would otherwise count as "/tasks".
     */
    @ModelAttribute("navSection")
    String navSection(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        for (String[] rule : SECTIONS) {
            if (path.equals(rule[0]) || path.startsWith(rule[0] + "/")) {
                return rule[1];
            }
        }
        return "";
    }

    private static final String[][] SECTIONS = {
            {"/dashboard", "dashboard"}, {"/org", "org"}, {"/equipment", "equipment"},
            {"/tasks/mine", "mine"}, {"/tasks", "tasks"}, {"/task-cards", "task-cards"},
            {"/history", "history"}, {"/calculator", "calculator"}, {"/admin/users", "users"}, {"/admin/audit", "audit"},
            {"/account", "account"}};
}
